"""
전체 휴게소·졸음쉼터 검증 테스트용 픽스처를 만든다.

  - src/test/resources/fixtures/all-rest-areas.json   : rest_area 전체 (로컬 DB)
  - src/test/resources/fixtures/all-sleep-areas.json  : sleep_area 전체 (로컬 DB)
  - src/test/resources/fixtures/area-road-segments.json
        각 곳 옆을 실제로 지나간 과거 검색 경로(route 테이블)에서, 가장 가까운 지점 앞뒤 2km 를 잘라 낸 구간.
        기준 방향(진입 방위각, 없으면 가장 가까운 통과의 진행 방향)과 그 반대 방향에서 한 구간씩 고른다.

실행 (로컬 Docker PostGIS, 데이터 SQL 03·04·05 를 적용한 DB):
    python -I scripts/build_area_fixtures.py rsf-local-pg16 rsf_alltest

route 테이블의 경로는 서비스가 저장한 네이버(옛 데이터는 카카오) 길찾기 결과다.
기존 픽스처 routes.json 과 같은 성격이며, 테스트 검증에만 쓴다.
"""
import json
import math
import subprocess
import sys
from pathlib import Path

CONTAINER, DB = sys.argv[1], sys.argv[2]
OUT = Path(__file__).resolve().parent.parent / "src" / "test" / "resources" / "fixtures"
HALF_WINDOW_M = 2000
CANDIDATES = 300
ENDPOINT_MARGIN_DEG = 0.015  # 약 1.5km
HEADING_TOLERANCE = 45  # 기준 방향 ±45° 를 같은 방향으로 본다 (교차 도로 제외)


def psql(sql):
    out = subprocess.run(["docker", "exec", "-i", CONTAINER, "psql", "-U", "postgres", "-d", DB, "-AtqX", "-F", "\t"],
                         input=sql.encode("utf-8"), capture_output=True, check=True).stdout.decode("utf-8")
    return [line.split("\t") for line in out.splitlines() if line]


def write(name, data):
    (OUT / name).write_text(json.dumps(data, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")


def bearing(lat1, lng1, lat2, lng2):
    p1, p2, dl = map(math.radians, (lat1, lat2, lng2 - lng1))
    y = math.sin(dl) * math.cos(p2)
    x = math.cos(p1) * math.sin(p2) - math.sin(p1) * math.cos(p2) * math.cos(dl)
    return math.degrees(math.atan2(y, x)) % 360


def diff(a, b):
    d = abs(a - b) % 360
    return 360 - d if d > 180 else d


rest = [json.loads(r[0]) for r in psql("""
select json_build_object('id', rest_area_id, 'name', name, 'routeName', route_name, 'routeDirection', route_direction,
       'type', type, 'roadType', road_type, 'latitude', latitude, 'longitude', longitude, 'accessBearing', access_bearing)
from rest_area order by rest_area_id;""")]
sleep = [json.loads(r[0]) for r in psql("""
select json_build_object('id', sleep_area_id, 'name', sleep_area_name, 'routeType', route_type, 'routeName', route_name,
       'routeDirection', route_direction, 'latitude', latitude, 'longitude', longitude,
       'accessBearing', access_bearing, 'directionConfirmed', direction_confirmed)
from sleep_area order by sleep_area_id;""")]
write("all-rest-areas.json", rest)
write("all-sleep-areas.json", sleep)
print("rest", len(rest), "sleep", len(sleep))

# 1단계: 각 곳 주변(약 1.3km 상자)만 잘라 낸 과거 경로 조각으로 거리와 진행 방향을 잰다.
#   전체 경로(수천 개 좌표)로 계산하면 느려서, 후보를 많이 볼 수 있도록 조각으로 계산한다.
#   반경 안 경로 중 CANDIDATES 개를 고정된 순서로 섞어 고른다 (두 방향이 통행량 비율대로 섞인다).
rows = psql(f"""
with places as (
  select 'R' || rest_area_id as key, st_setsrid(st_makepoint(longitude, latitude), 4326) as pt, 500 as radius from rest_area
  union all
  select 'S' || sleep_area_id, st_setsrid(st_makepoint(longitude, latitude), 4326), 300 from sleep_area
)
select p.key, c.route_id, round(st_distance(st_closestpoint(c.piece, p.pt)::geography, p.pt::geography)::numeric, 1) as dist,
       st_y(st_lineinterpolatepoint(c.piece, greatest(0, c.f - 0.12))), st_x(st_lineinterpolatepoint(c.piece, greatest(0, c.f - 0.12))),
       st_y(st_lineinterpolatepoint(c.piece, least(1, c.f + 0.12))), st_x(st_lineinterpolatepoint(c.piece, least(1, c.f + 0.12)))
from places p
cross join lateral (
  select k.route_id, part.geom as piece, st_linelocatepoint(part.geom, p.pt) as f
  from (select r.route_id, r.line_string from route r
        where st_dwithin(r.line_string, p.pt, p.radius / 85000.0)
          -- 그곳에서 출발하거나 그곳에 도착한 경로는 주차장을 드나드는 방향이 잡히므로 뺀다
          and not st_dwithin(st_startpoint(r.line_string), p.pt, {ENDPOINT_MARGIN_DEG})
          and not st_dwithin(st_endpoint(r.line_string), p.pt, {ENDPOINT_MARGIN_DEG})
        -- 가까운 순으로 자르면 통행이 많은 차로 한쪽 경로로만 후보가 찬다. 반경 안 경로를 고정된 순서로 섞어 고른다
        order by md5(r.route_id::text || p.key) limit {CANDIDATES}) k
  cross join lateral (
    select d.geom from st_dump(st_clipbybox2d(k.line_string, st_expand(p.pt, 0.006))) d
    where st_geometrytype(d.geom) = 'ST_LineString'
    order by d.geom <-> p.pt limit 1) part
) c
where st_distance(st_closestpoint(c.piece, p.pt)::geography, p.pt::geography) <= p.radius;""")
print("candidate passes", len(rows))

passes = {}
for key, route_id, dist, la1, ln1, la2, ln2 in rows:
    if (la1, ln1) == (la2, ln2):
        continue
    heading = bearing(float(la1), float(ln1), float(la2), float(ln2))
    passes.setdefault(key, []).append({"routeId": int(route_id), "distance": float(dist), "heading": heading})

chosen = {}
for prefix, places in (("R", rest), ("S", sleep)):
    for place in places:
        key = f"{prefix}{place['id']}"
        cands = sorted(passes.get(key, []), key=lambda c: c["distance"])
        if not cands:
            continue
        reference = place["accessBearing"] if place["accessBearing"] is not None else cands[0]["heading"]
        picked = {}
        for direction, target in (("forward", reference), ("reverse", (reference + 180) % 360)):
            same = [c for c in cands if diff(c["heading"], target) <= HEADING_TOLERANCE]
            if same:
                picked[direction] = same[0]
        chosen[key] = (reference, picked)

# 2단계: 고른 구간만 최근접점 앞뒤 2km 로 잘라 낸다
values = ",".join(f"('{key}', {c['routeId']}, '{direction}')"
                  for key, (_, picked) in chosen.items() for direction, c in picked.items())
cut = psql(f"""
with pick(key, route_id, direction) as (values {values}),
places as (
  select 'R' || rest_area_id as key, st_setsrid(st_makepoint(longitude, latitude), 4326) as pt from rest_area
  union all
  select 'S' || sleep_area_id, st_setsrid(st_makepoint(longitude, latitude), 4326) from sleep_area
)
select k.key, k.direction,
       st_asencodedpolyline(st_linesubstring(r.line_string, greatest(0, f - {HALF_WINDOW_M} / len), least(1, f + {HALF_WINDOW_M} / len)), 5)
from pick k join places p using (key) join route r using (route_id)
cross join lateral (select st_linelocatepoint(r.line_string, p.pt) as f, nullif(r.distance, '')::float as len) x
where len > 0;""")
polylines = {(key, direction): poly for key, direction, poly in cut}

segments = {}
for key, (reference, picked) in chosen.items():
    entry = {"reference": round(reference, 1)}
    for direction, c in picked.items():
        poly = polylines.get((key, direction))
        if poly:
            entry[direction] = {"routeId": c["routeId"], "distance": c["distance"], "heading": round(c["heading"], 1), "polyline": poly}
    segments[key] = entry

write("area-road-segments.json", segments)
both = sum(1 for s in segments.values() if "forward" in s and "reverse" in s)
print("places with segments", len(segments), "both directions", both,
      "no route", len(rest) + len(sleep) - len(segments))
