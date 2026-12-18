package com.restspotfinder.domain.route.entity;

import org.locationtech.jts.geom.Coordinate;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

/**
 * 카카오모빌리티 자동차 길찾기 결과 하나.
 * <p>
 * 카카오 약관상 결과를 저장·캐시할 수 없으므로 DB 엔티티로 쓰지 않고, 요청 처리 중에만 쓴다.
 *
 * @param priority        탐색 우선순위 (RECOMMEND / TIME / DISTANCE)
 * @param distanceMeters  전체 거리 (m)
 * @param durationSeconds 예상 소요 시간 (초)
 * @param tollFare        통행료 (원)
 * @param path            경로 좌표 (x = 경도, y = 위도)
 * @param roadNames       지나는 도로 이름, 같은 이름이 이어지면 한 번만
 */
public record KakaoRoute(String priority, int distanceMeters, int durationSeconds, int tollFare,
                         Coordinate[] path, List<String> roadNames) {

    public static KakaoRoute from(JsonNode route) {
        JsonNode summary = route.path("summary");
        List<Coordinate> path = new ArrayList<>();
        List<String> roadNames = new ArrayList<>();

        for (JsonNode section : route.path("sections")) {
            for (JsonNode road : section.path("roads")) {
                addRoadName(roadNames, road.path("name").asString(""));
                JsonNode vertexes = road.path("vertexes");
                for (int i = 0; i + 1 < vertexes.size(); i += 2) {
                    addPoint(path, new Coordinate(vertexes.get(i).asDouble(), vertexes.get(i + 1).asDouble()));
                }
            }
        }

        return new KakaoRoute(
                summary.path("priority").asString(""),
                summary.path("distance").asInt(),
                summary.path("duration").asInt(),
                summary.path("fare").path("toll").asInt(),
                path.toArray(new Coordinate[0]),
                List.copyOf(roadNames));
    }

    /** 도로 경계에서는 앞 도로의 끝점과 다음 도로의 시작점이 같으므로 한 번만 넣는다 */
    private static void addPoint(List<Coordinate> path, Coordinate point) {
        if (path.isEmpty() || !path.getLast().equals2D(point)) {
            path.add(point);
        }
    }

    private static void addRoadName(List<String> roadNames, String name) {
        if (!name.isBlank() && (roadNames.isEmpty() || !roadNames.getLast().equals(name))) {
            roadNames.add(name);
        }
    }
}
