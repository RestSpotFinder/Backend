"""
과거 검색 경로가 지나가지 않은 휴게소·졸음쉼터에 대해 네이버 Directions 5 로 실제 경로를 받아 검증용 구간을 만든다.

  입력: src/test/resources/fixtures/all-rest-areas.json, all-sleep-areas.json, area-road-segments.json
  출력: src/test/resources/fixtures/area-road-live-segments.json

곳마다
  1. 브이월드 국가 표준 노드링크에서 가장 가까운 도로 링크(진행 방향별)를 찾아 그 위의 점과 진행 방향을 구한다.
     반대 방향 링크도 찾는다. 고속도로 휴게소는 고속국도 본선, 나머지는 고속국도가 아닌 도로에서 찾는다.
  2. 그 점을 경유지로 넣고, 도로를 따라 앞뒤 2.5km(안 되면 1.2km, 0.6km) 간 지점을 출발·도착으로 두 방향 경로를 받는다.
  3. 경로에서 그곳과 가장 가까운 점 앞뒤 2km 를 잘라 encoded polyline 으로 저장하고,
     guide 안내 코드로 만든 고속도로 구간(path 인덱스)을 잘라 낸 구간 기준으로 다시 적는다.
네이버 원본 응답은 캐시 폴더에만 두고 저장소에는 잘라 낸 구간만 넣는다.

실행:
    python -I scripts/fetch_live_segments.py <네이버 키 파일(route-comparison.env)> <캐시 폴더> <브이월드 키 파일>
"""
import hashlib
import json
import math
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ENV_FILE, CACHE = Path(sys.argv[1]), Path(sys.argv[2])
FIX = Path(__file__).resolve().parent.parent / "src" / "test" / "resources" / "fixtures"
CACHE.mkdir(parents=True, exist_ok=True)
DIRECTIONS_URL = "https://maps.apigw.ntruss.com/map-direction/v1/driving"
HALF_WINDOW_M = 2000
OFFSETS_M = (2500, 1200, 600)
HEADING_TOLERANCE = 45
UTURN_CHECK_M = 700
DRIVABLE = ["motorway", "trunk", "primary", "secondary", "tertiary", "unclassified",
            "motorway_link", "trunk_link", "primary_link", "secondary_link", "tertiary_link", "residential"]
EXPRESSWAY_ENTRY = {50, 57, 66}
EXPRESSWAY_END = {51, 58, 67, 52, 53, 59, 60, 68, 69, 75, 76, 77, 78, 79, 80}
EARTH_R = 6_371_008.8
MAX_CALLS = 400  # 네이버 호출 상한 (곳당 2방향 × 최대 3번, 캐시된 응답은 세지 않음)
calls = 0

VWORLD_KEY = Path(sys.argv[3]).read_text(encoding="utf-8").strip()
env = {}
for line in ENV_FILE.read_text(encoding="utf-8").splitlines():
    if "=" in line and not line.startswith("#"):
        k, v = line.strip().split("=", 1)
        env[k] = v


def hav(a, b, c, d):
    p = math.pi / 180
    x = math.sin((c - a) * p / 2) ** 2 + math.cos(a * p) * math.cos(c * p) * math.sin((d - b) * p / 2) ** 2
    return 2 * EARTH_R * math.asin(min(1, math.sqrt(x)))


def bearing(a, b, c, d):
    p1, p2, dl = map(math.radians, (a, c, d - b))
    return math.degrees(math.atan2(math.sin(dl) * math.cos(p2),
                                   math.cos(p1) * math.sin(p2) - math.sin(p1) * math.cos(p2) * math.cos(dl))) % 360


def diff(a, b):
    d = abs(a - b) % 360
    return 360 - d if d > 180 else d


def dest(lat, lng, brg, meters):
    dl, th, p1, l1 = meters / EARTH_R, math.radians(brg), math.radians(lat), math.radians(lng)
    p2 = math.asin(math.sin(p1) * math.cos(dl) + math.cos(p1) * math.sin(dl) * math.cos(th))
    l2 = l1 + math.atan2(math.sin(th) * math.sin(dl) * math.cos(p1), math.cos(dl) - math.sin(p1) * math.sin(p2))
    return math.degrees(p2), math.degrees(l2)


def cached(name, fetch):
    f = CACHE / name
    if f.exists():
        return json.loads(f.read_text(encoding="utf-8"))
    data = fetch()
    f.write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")
    return data


def http_json(req, timeout=90):
    for attempt in range(6):
        try:
            return json.load(urllib.request.urlopen(req, timeout=timeout))
        except urllib.error.HTTPError as e:
            if 400 <= e.code < 500 and e.code != 429:  # 요청이 잘못된 것: 다시 해도 같다. 본문(JSON)을 그대로 돌려준다
                body = e.read().decode("utf-8", "replace")
                try:
                    return json.loads(body)
                except ValueError:
                    return {"code": -e.code, "message": body[:200]}
            print("   retry", attempt, e)
            time.sleep(10 * (attempt + 1))
        except Exception as e:  # 일시 오류(504 등)는 쉬었다 다시
            print("   retry", attempt, e)
            time.sleep(10 * (attempt + 1))
    raise RuntimeError("요청 실패")


def road_links(key, lat, lng):
    """브이월드 국가 표준 노드링크(LT_L_MOCTLINK) 중 300m 안에 걸친 링크. 링크마다 한 진행 방향이다.
    고속국도이면서 제한속도 80 이상이면 본선(motorway), 고속국도 나머지는 연결로(motorway_link), 그 밖은 일반도로로 본다."""
    def fetch():
        time.sleep(0.3)
        q = urllib.parse.urlencode({"service": "data", "request": "GetFeature", "data": "LT_L_MOCTLINK", "key": VWORLD_KEY,
                                    "domain": "localhost", "geomFilter": f"POINT({lng} {lat})", "buffer": "300",
                                    "format": "json", "crs": "EPSG:4326", "size": "1000"})
        res = http_json(urllib.request.Request("https://api.vworld.kr/req/data?" + q,
                                               headers={"User-Agent": "RestSpotFinder-data/1.0"}), timeout=30)["response"]
        if res["status"] == "NOT_FOUND":
            return []
        if res["status"] != "OK":
            raise RuntimeError(f"브이월드 오류 {res.get('error')}")
        return res["result"]["featureCollection"]["features"]

    ways = []
    for f in cached(f"vworld_{key}.json", fetch):
        prop = f["properties"]
        expressway = prop.get("rd_rank_h") == "고속국도"
        speed = int(prop.get("max_spd") or 0)
        highway = ("motorway" if speed >= 80 else "motorway_link") if expressway else "primary"
        for n, line in enumerate(f["geometry"]["coordinates"]):
            ways.append({"id": f"{prop['link_id']}-{n}", "tags": {"highway": highway, "oneway": "yes", "name": prop.get("road_name", "")},
                         "geometry": [{"lat": c[1], "lon": c[0]} for c in line]})
    return ways


def naver(start, goal, waypoint):
    params = {"start": f"{start[1]},{start[0]}", "goal": f"{goal[1]},{goal[0]}",
              "waypoints": f"{waypoint[1]},{waypoint[0]}", "option": "traoptimal"}
    name = "naver_" + hashlib.md5(json.dumps(params, sort_keys=True).encode()).hexdigest() + ".json"

    if calls >= MAX_CALLS and not (CACHE / name).exists():
        return {"code": -1, "message": f"네이버 호출 상한 {MAX_CALLS} 도달"}

    def fetch():
        global calls
        calls += 1
        if calls > MAX_CALLS:
            return {"code": -1, "message": f"네이버 호출 상한 {MAX_CALLS} 도달"}
        time.sleep(0.3)
        req = urllib.request.Request(DIRECTIONS_URL + "?" + urllib.parse.urlencode(params),
                                     headers={"x-ncp-apigw-api-key-id": env["NCP_CLIENT_ID"],
                                              "x-ncp-apigw-api-key": env["NCP_CLIENT_SECRET"]})
        return http_json(req, timeout=30)
    return cached(name, fetch)


def nearest_on_way(way, lat, lng):
    """(거리, 도로 위 점, 그 구간의 진행 방향)"""
    g = way["geometry"]
    mx, my = 111195 * math.cos(math.radians(lat)), 111195
    best = None
    for i in range(len(g) - 1):
        ax, ay = (g[i]["lon"] - lng) * mx, (g[i]["lat"] - lat) * my
        bx, by = (g[i + 1]["lon"] - lng) * mx, (g[i + 1]["lat"] - lat) * my
        dx, dy = bx - ax, by - ay
        length = dx * dx + dy * dy
        t = 0 if length == 0 else max(0, min(1, -(ax * dx + ay * dy) / length))
        dist = math.hypot(ax + t * dx, ay + t * dy)
        if best is None or dist < best[0]:
            point = (lat + (ay + t * dy) / my, lng + (ax + t * dx) / mx)
            best = (dist, point, bearing(g[i]["lat"], g[i]["lon"], g[i + 1]["lat"], g[i + 1]["lon"]), i)
    return best


def walk(ways, way, seg, point, forward, meters):
    """도로선을 따라 point 에서 forward(꼭짓점 순서) 또는 반대로 meters 만큼 간 점.
    선이 끝나면 그 끝점에 이어진 다른 길(같은 진행 방향에 가까운 것)로 넘어간다. 더 갈 곳이 없으면 끝점"""
    cur, left, used = point, meters, {way["id"]}
    g = [(n["lat"], n["lon"]) for n in way["geometry"]]
    if not forward:
        g, seg = g[::-1], len(g) - 2 - seg
    idx = seg + 1
    while True:
        while idx < len(g):
            d = hav(*cur, *g[idx])
            if d >= left:
                return dest(*cur, bearing(*cur, *g[idx]), left)
            left -= d
            prev, cur = cur, g[idx]
            idx += 1
        heading = bearing(*prev, *cur) if prev != cur else None
        nxt = None
        for w in ways:
            if w["id"] in used or w.get("tags", {}).get("highway") == "service":
                continue
            wg = [(n["lat"], n["lon"]) for n in w["geometry"]]
            for cand in (wg, wg[::-1]):
                if cand[0] == cur and len(cand) > 1:
                    turn = diff(bearing(*cand[0], *cand[1]), heading) if heading is not None else 0
                    if nxt is None or turn < nxt[0]:
                        nxt = (turn, w, cand)
        if nxt is None or nxt[0] > 100:
            return cur
        used.add(nxt[1]["id"])
        g, idx = nxt[2], 1


ALL_WAYS = []


def road_points(ways, lat, lng, expressway):
    """가장 가까운 차도 위의 점 두 개: (점, 진행 방향) 를 두 방향으로"""
    cands = []
    for w in ways:
        hw = w.get("tags", {}).get("highway", "")
        if expressway and hw != "motorway":
            continue
        if not expressway and hw.startswith("motorway"):
            continue
        dist, point, heading, seg = nearest_on_way(w, lat, lng)
        along = w.get("tags", {}).get("oneway") != "-1"
        if not along:
            heading = (heading + 180) % 360
        cands.append((dist, point, heading, w, seg, along))
    if not cands:
        return None
    cands.sort(key=lambda c: c[0])
    first = cands[0]
    way = first[3]
    if way.get("tags", {}).get("oneway") in ("yes", "-1") or way["tags"].get("highway") == "motorway":
        opposite = [c for c in cands[1:] if diff(c[2], first[2]) > 135 and c[0] < first[0] + 150
                    and c[3]["tags"].get("highway") == way["tags"].get("highway")]
        if opposite:
            return [drive(first, True), drive(opposite[0], True)]
    return [drive(first, True), drive(first, False)]


def drive(cand, same_way):
    """(도로 위 점, 진행 방향, 출발점 찾기, 도착점 찾기)"""
    _, point, heading, way, seg, along = cand
    forward = along if same_way else not along
    if not same_way:
        heading = (heading + 180) % 360
    return (point, heading,
            lambda m: walk(ALL_WAYS, way, seg, point, not forward, m),
            lambda m: walk(ALL_WAYS, way, seg, point, forward, m))


def expressway_ranges(guides, last):
    out, start = [], None
    for g in guides:
        if g["type"] in EXPRESSWAY_ENTRY:
            if start is None:
                start = g["pointIndex"]
        elif g["type"] in EXPRESSWAY_END and start is not None:
            out.append((start, g["pointIndex"]))
            start = None
    if start is not None:
        out.append((start, last))
    return out


def encode_polyline(points):
    def enc(v):
        v = ~(v << 1) if v < 0 else v << 1
        s = ""
        while v >= 0x20:
            s += chr((0x20 | (v & 0x1f)) + 63)
            v >>= 5
        return s + chr(v + 63)
    out, plat, plng = "", 0, 0
    for lat, lng in points:
        ilat, ilng = round(lat * 1e5), round(lng * 1e5)
        out += enc(ilat - plat) + enc(ilng - plng)
        plat, plng = ilat, ilng
    return out


def cut(route, lat, lng):
    """그곳과 가장 가까운 꼭짓점 앞뒤 2km 를 잘라 (거리, 진행 방향, polyline, 고속도로 구간) 을 돌려준다"""
    path = [(p[1], p[0]) for p in route["path"]]
    cum = [0.0]
    for i in range(1, len(path)):
        cum.append(cum[-1] + hav(*path[i - 1], *path[i]))
    near = min(range(len(path)), key=lambda i: hav(lat, lng, *path[i]))
    lo = near
    while lo > 0 and cum[near] - cum[lo - 1] <= HALF_WINDOW_M:
        lo -= 1
    hi = near
    while hi < len(path) - 1 and cum[hi + 1] - cum[near] <= HALF_WINDOW_M:
        hi += 1
    if hi - lo < 2 or near - lo < 1 or hi - near < 1:
        return None
    # 출발·도착점이 그곳 가까이면 골목을 드나들거나 되돌아 나오는 움직임이 반경 안에 들어와 판정을 흐린다
    if hav(lat, lng, *path[0]) < UTURN_CHECK_M or hav(lat, lng, *path[-1]) < UTURN_CHECK_M:
        return None
    # 그곳 가까이서 되돌아 나오는(U턴) 경로도 같은 곳을 반대로 한 번 더 지난다: 앞뒤 30m 진행 방향이 150° 넘게 다르면 버린다
    def point_at(target):
        j = max(0, min(len(cum) - 2, next((i for i in range(len(cum) - 1) if cum[i + 1] >= target), len(cum) - 2)))
        seg = cum[j + 1] - cum[j]
        t = 0 if seg == 0 else max(0, min(1, (target - cum[j]) / seg))
        return path[j][0] + t * (path[j + 1][0] - path[j][0]), path[j][1] + t * (path[j + 1][1] - path[j][1])
    for k in range(lo + 1, hi):
        if hav(lat, lng, *path[k]) < UTURN_CHECK_M:
            here = path[k]
            if diff(bearing(*point_at(cum[k] - 30), *here), bearing(*here, *point_at(cum[k] + 30))) > 150:
                return None
    before = next(i for i in range(near, lo - 1, -1) if cum[near] - cum[i] >= 150 or i == lo)
    after = next(i for i in range(near, hi + 1) if cum[i] - cum[near] >= 150 or i == hi)
    heading = bearing(*path[before], *path[after])
    ranges = []
    for s, e in expressway_ranges(route.get("guide", []), len(path) - 1):
        s2, e2 = max(s, lo), min(e, hi)
        if s2 < e2:
            ranges.append(f"{s2 - lo}-{e2 - lo}")
    return {"distance": round(hav(lat, lng, *path[near]), 1), "heading": round(heading, 1),
            "polyline": encode_polyline(path[lo:hi + 1]), "expresswayRanges": ",".join(ranges)}


def fetch_direction(lat, lng, drive_info):
    point, heading, back, ahead = drive_info
    tries = [(back(m), ahead(m)) for m in OFFSETS_M]  # 도로선을 따라
    tries += [(dest(*point, heading + 180, m), dest(*point, heading, m)) for m in OFFSETS_M[1:]]  # 선이 짧으면 직선으로
    seen = set()
    for start, goal in tries:
        if hav(*start, *goal) < 300 or (start, goal) in seen:
            continue
        seen.add((start, goal))
        res = naver(start, goal, point)
        if "error" in res:
            res = res["error"]
        if res.get("code") != 0:
            continue
        seg = cut(res["route"]["traoptimal"][0], lat, lng)
        if seg and diff(seg["heading"], heading) <= 90:
            return seg
        if len(seen) >= 3:
            break
    return None


rest = json.loads((FIX / "all-rest-areas.json").read_text(encoding="utf-8"))
sleep = json.loads((FIX / "all-sleep-areas.json").read_text(encoding="utf-8"))
historical = json.loads((FIX / "area-road-segments.json").read_text(encoding="utf-8"))

targets = []
for r in rest:
    if f"R{r['id']}" not in historical:
        targets.append((f"R{r['id']}", r, 500, r["roadType"] == "고속도로"))
for s in sleep:
    if f"S{s['id']}" not in historical and s["directionConfirmed"]:
        targets.append((f"S{s['id']}", s, 300, s["routeType"] == "고속국도"))
print("대상", len(targets))

live, failed = {}, {}
for n, (key, place, radius, expressway) in enumerate(targets, 1):
    lat, lng = place["latitude"], place["longitude"]
    ways = road_links(key, lat, lng)
    ALL_WAYS = ways
    points = road_points(ways, lat, lng, expressway)
    if not points:
        failed[key] = "표준 노드링크 도로가 300m 안에 없음"
        print(n, key, place["name"], "→", failed[key])
        continue
    segs = [s for s in (fetch_direction(lat, lng, d) for d in points) if s and s["distance"] <= radius]
    if not segs:
        failed[key] = "경로를 받았지만 반경 안을 지나지 않음"
        print(n, key, place["name"], "→", failed[key])
        continue
    reference = place["accessBearing"] if place["accessBearing"] is not None else min(segs, key=lambda s: s["distance"])["heading"]
    entry = {"reference": round(reference, 1)}
    for direction, target in (("forward", reference), ("reverse", (reference + 180) % 360)):
        same = sorted((s for s in segs if diff(s["heading"], target) <= HEADING_TOLERANCE), key=lambda s: s["distance"])
        if same:
            entry[direction] = {"routeId": 0, **same[0]}
    live[key] = entry
    print(n, key, place["name"], {d: (entry[d]["heading"], entry[d]["distance"], entry[d]["expresswayRanges"]) for d in ("forward", "reverse") if d in entry})

out = {"_note": "과거 검색 경로가 없는 곳을 네이버 Directions 5 로 받은 구간 (scripts/fetch_live_segments.py, 2026-12-18)",
       "_failed": failed, **live}
(FIX / "area-road-live-segments.json").write_text(json.dumps(out, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
print("네이버 호출", calls)
print("구간", len(live), "양방향", sum(1 for v in live.values() if "forward" in v and "reverse" in v), "실패", len(failed))
