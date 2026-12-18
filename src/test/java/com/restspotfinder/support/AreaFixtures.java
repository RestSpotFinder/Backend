package com.restspotfinder.support;

import com.restspotfinder.domain.restarea.entity.RestArea;
import com.restspotfinder.domain.route.geo.ExpresswayRanges;
import com.restspotfinder.domain.route.geo.RoutePath;
import com.restspotfinder.domain.sleeparea.domain.SleepArea;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 전체 휴게소·졸음쉼터 픽스처와, 각 곳 옆을 실제로 지나간 경로 구간을 읽는다.
 * 픽스처는 scripts/build_area_fixtures.py 로 로컬 DB(데이터 SQL 03·04·05 적용)에서 만든다.
 */
public final class AreaFixtures {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final double EARTH_RADIUS_M = 6_371_008.8;

    private static List<RestArea> restAreas;
    private static List<SleepArea> sleepAreas;
    private static Map<String, RoadSegments> segments;

    private AreaFixtures() {
    }

    public static synchronized List<RestArea> restAreas() {
        if (restAreas == null) {
            List<RestArea> list = new ArrayList<>();
            for (JsonNode node : read("/fixtures/all-rest-areas.json")) {
                list.add(RestArea.builder()
                        .restAreaId(node.get("id").asLong())
                        .name(node.get("name").asString())
                        .routeName(text(node, "routeName"))
                        .routeDirection(text(node, "routeDirection"))
                        .type(text(node, "type"))
                        .roadType(text(node, "roadType"))
                        .latitude(node.get("latitude").asDouble())
                        .longitude(node.get("longitude").asDouble())
                        .accessBearing(integer(node, "accessBearing"))
                        .build());
            }
            restAreas = List.copyOf(list);
        }
        return restAreas;
    }

    public static synchronized List<SleepArea> sleepAreas() {
        if (sleepAreas == null) {
            List<SleepArea> list = new ArrayList<>();
            for (JsonNode node : read("/fixtures/all-sleep-areas.json")) {
                list.add(SleepArea.builder()
                        .sleepAreaId(node.get("id").asLong())
                        .sleepAreaName(node.get("name").asString())
                        .routeType(text(node, "routeType"))
                        .routeName(text(node, "routeName"))
                        .routeDirection(text(node, "routeDirection"))
                        .latitude(node.get("latitude").asDouble())
                        .longitude(node.get("longitude").asDouble())
                        .accessBearing(integer(node, "accessBearing"))
                        .directionConfirmed(node.get("directionConfirmed").asBoolean())
                        .build());
            }
            sleepAreas = List.copyOf(list);
        }
        return sleepAreas;
    }

    /**
     * 키: 휴게소 "R{id}", 졸음쉼터 "S{id}".
     * 과거 검색 경로 구간(area-road-segments.json)이 기본이고, 그것이 없는 곳은 네이버로 받은 구간(area-road-live-segments.json)을 쓴다.
     */
    public static synchronized Map<String, RoadSegments> roadSegments() {
        if (segments == null) {
            Map<String, RoadSegments> map = new LinkedHashMap<>();
            readSegments("/fixtures/area-road-segments.json", map);
            readSegments("/fixtures/area-road-live-segments.json", map);
            segments = map;
        }
        return segments;
    }

    /** 네이버 구간을 받지 못한 곳과 그 이유 */
    public static synchronized Map<String, String> liveSegmentFailures() {
        Map<String, String> map = new LinkedHashMap<>();
        JsonNode failed = read("/fixtures/area-road-live-segments.json").get("_failed");
        if (failed != null) {
            failed.properties().forEach(e -> map.put(e.getKey(), e.getValue().asString()));
        }
        return map;
    }

    private static void readSegments(String path, Map<String, RoadSegments> map) {
        for (Map.Entry<String, JsonNode> entry : read(path).properties()) {
            if (entry.getKey().startsWith("_") || map.containsKey(entry.getKey())) {
                continue;
            }
            JsonNode node = entry.getValue();
            map.put(entry.getKey(), new RoadSegments(node.get("reference").asDouble(),
                    segment(node.get("forward")), segment(node.get("reverse"))));
        }
    }

    public static String label(RestArea restArea) {
        return "R" + restArea.getRestAreaId() + " " + restArea.getName()
                + (blank(restArea.getRouteDirection()) ? "" : " / " + restArea.getRouteDirection())
                + " [" + restArea.getRoadType() + "]";
    }

    public static String label(SleepArea sleepArea) {
        return "S" + sleepArea.getSleepAreaId() + " " + sleepArea.getSleepAreaName() + " / " + sleepArea.getRouteName()
                + " " + sleepArea.getRouteDirection();
    }

    /**
     * 대상 지점을 진행 방향 오른쪽 sideMeters 에 두고 heading 방향으로 곧게 지나가는 10km 경로.
     * 꼭짓점은 100m 간격이다.
     */
    public static RoutePath straightRoadPassing(double lat, double lng, double heading, double sideMeters) {
        return straightRoad(lat, lng, heading, sideMeters, false);
    }

    /** {@link #straightRoadPassing} 와 같은 도로를 반대 방향으로 지나가는 경로 (대상 지점은 왼쪽) */
    public static RoutePath sameRoadReversed(double lat, double lng, double heading, double sideMeters) {
        return straightRoad(lat, lng, heading, sideMeters, true);
    }

    private static RoutePath straightRoad(double lat, double lng, double heading, double sideMeters, boolean reverse) {
        double[] onRoad = destination(lat, lng, heading - 90, sideMeters);
        double[][] points = new double[101][];
        for (int i = 0; i <= 100; i++) {
            double along = (reverse ? 50 - i : i - 50) * 100.0;
            points[i] = destination(onRoad[0], onRoad[1], heading, along);
        }
        return RoutePath.ofLatLng(points);
    }

    /** 시작점에서 bearing 방향으로 meters 만큼 간 {위도, 경도} */
    public static double[] destination(double lat, double lng, double bearing, double meters) {
        double delta = meters / EARTH_RADIUS_M;
        double theta = Math.toRadians(bearing);
        double phi1 = Math.toRadians(lat);
        double lambda1 = Math.toRadians(lng);
        double phi2 = Math.asin(Math.sin(phi1) * Math.cos(delta) + Math.cos(phi1) * Math.sin(delta) * Math.cos(theta));
        double lambda2 = lambda1 + Math.atan2(Math.sin(theta) * Math.sin(delta) * Math.cos(phi1),
                Math.cos(delta) - Math.sin(phi1) * Math.sin(phi2));
        return new double[]{Math.toDegrees(phi2), Math.toDegrees(lambda2)};
    }

    public static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static Segment segment(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        return new Segment(node.get("routeId").asLong(), node.get("distance").asDouble(), node.get("heading").asDouble(),
                node.get("polyline").asString(), text(node, "expresswayRanges"));
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asString();
    }

    private static Integer integer(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asInt();
    }

    private static JsonNode read(String path) {
        try (InputStream in = AreaFixtures.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("픽스처 없음: " + path);
            }
            return OBJECT_MAPPER.readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * 한 곳 옆을 지나간 실제 경로 구간.
     *
     * @param reference 기준 방향(진입 방위각, 없으면 가장 가까운 통과의 진행 방향)
     * @param forward   기준 방향 ±45° 로 지나간 구간 중 가장 가까운 것. 없으면 null
     * @param reverse   반대 방향 구간. 없으면 null
     */
    public record RoadSegments(double reference, Segment forward, Segment reverse) {
    }

    /**
     * 경로에서 최근접점 앞뒤 2km 를 잘라 낸 구간.
     *
     * @param routeId          과거 검색 경로의 route_id. 네이버로 새로 받은 구간은 0
     * @param expresswayRanges 네이버 guide 로 만든 고속도로 구간(이 구간의 path 인덱스). 과거 경로는 guide 가 없어 null(모름)
     */
    public record Segment(long routeId, double distanceMeters, double heading, String polyline, String expresswayRanges) {
        public boolean live() {
            return routeId == 0;
        }

        public ExpresswayRanges.Spans spans(RoutePath path) {
            return ExpresswayRanges.decode(expresswayRanges).toSpans(path);
        }
    }
}
