package com.restspotfinder.domain.route.entity;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import com.restspotfinder.domain.route.enums.RouteOption;
import com.restspotfinder.domain.route.geo.ExpresswayRanges;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import org.locationtech.jts.geom.Coordinate;

import java.util.ArrayList;
import java.util.List;


@Getter
@Builder
@AllArgsConstructor
public class NaverRoute {
    private RouteOption option; // 경로 옵션
    private String distance; // 거리 단위 (m)
    private String duration; // 시간 단위 (ms)
    private String tollFare; // 통행료
    private String fuelPrice; // 연료비
    private Coordinate[] path;
    private ExpresswayRanges expresswayRanges; // 고속도로 구간 (guide 안내 코드 기준)

    public static NaverRoute from(JsonNode jsonNode, RouteOption option){
        return NaverRoute.builder()
                .option(option)
                .distance(extractText(jsonNode, option,"distance"))
                .duration(extractText(jsonNode, option,"duration"))
                .tollFare(extractText(jsonNode, option,"tollFare"))
                .fuelPrice(extractText(jsonNode, option,"fuelPrice"))
                .path(extractPath(jsonNode,option))
                .expresswayRanges(extractExpresswayRanges(jsonNode, option))
                .build();
    }

    public static List<NaverRoute> fromList(JsonNode jsonNode, List<RouteOption> optionList) {
        // 네이버가 일부 옵션의 경로를 내려주지 않는 경우가 있어, 응답에 있는 옵션만 변환한다
        return optionList.stream()
                .filter(option -> jsonNode.path("route").path(option.getValue()).path(0).has("path"))
                .map(option -> NaverRoute.from(jsonNode, option))
                .toList();
    }

    public static String extractText(JsonNode node, RouteOption option, String term){
       return node.get("route").get(option.getValue()).get(0).get("summary").get(term).asString();
    }

    /** guide 가 없으면 고속도로 구간을 알 수 없으므로 정보 없음으로 둔다 */
    public static ExpresswayRanges extractExpresswayRanges(JsonNode jsonNode, RouteOption option) {
        JsonNode route = jsonNode.path("route").path(option.getValue()).path(0);
        JsonNode guideNode = route.path("guide");
        if (!guideNode.isArray()) {
            return ExpresswayRanges.unknown();
        }
        List<ExpresswayRanges.Guide> guides = new ArrayList<>();
        for (JsonNode guide : guideNode) {
            guides.add(new ExpresswayRanges.Guide(guide.path("pointIndex").asInt(), guide.path("type").asInt()));
        }
        return ExpresswayRanges.fromGuides(guides, route.path("path").size() - 1);
    }

    public static Coordinate[] extractPath(JsonNode jsonNode, RouteOption option){
        ArrayNode pathNode = (ArrayNode) jsonNode.get("route").get(option.getValue()).get(0).get("path");
        List<Coordinate> path = new ArrayList<>();
        for (JsonNode node : pathNode) {
            double x = node.get(0).asDouble();
            double y = node.get(1).asDouble();
            path.add(new Coordinate(x, y));
        }
        return path.toArray(new Coordinate[0]);
    }
}
