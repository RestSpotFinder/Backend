package com.restspotfinder.domain.place.entity;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.stream.StreamSupport;

@Getter
@Builder
@AllArgsConstructor
public class NaverPlace {
    private String title;
    private String mapX; // x값
    private String mapY; // y값
    private String category;
    private String address;
    private String roadAddress;
    private String link;
    private String description;
    private String telephone;

    public static NaverPlace from(JsonNode node) {
        return NaverPlace.builder()
                .title(formatTitle(node.get("title").asString()))
                .mapX(formatX(node.get("mapx").asString()))
                .mapY(formatY(node.get("mapy").asString()))
                .category(formatCategory(node.get("category").asString()))
                .address(node.get("address").asString())
                .roadAddress(node.get("roadAddress").asString())
                .link(node.get("link").asString())
                .description(node.get("description").asString())
                .telephone(node.get("telephone").asString())
                .build();
    }

    public static List<NaverPlace> fromArray(ArrayNode arrayNode){
        return StreamSupport.stream(arrayNode.spliterator(), false)
                .map(NaverPlace::from)
                .toList();
    }

    private static String formatTitle(String title) {
        return title.replaceAll("<.*?>", "");
    }

    /** 경도. 소수 형식이면 그대로, 10^7 을 곱한 정수 형식(예: 1269706069)이면 소수점을 넣는다 */
    private static String formatX(String mapX) {
        return mapX.contains(".") ? mapX : mapX.substring(0, 3) + "." + mapX.substring(3);
    }

    /** 위도. 소수 형식이면 그대로, 10^7 을 곱한 정수 형식(예: 375549948)이면 소수점을 넣는다 */
    private static String formatY(String mapY) {
        return mapY.contains(".") ? mapY : mapY.substring(0, 2) + "." + mapY.substring(2);
    }

    private static String formatCategory(String category) {
        String[] parts = category.split(">");
        return parts[parts.length - 1];
    }

    public static NaverPlace fromJsonNode(JsonNode node) {
        String title = node.has("roadAddress") && !node.get("roadAddress").asString().isEmpty()
                ? node.get("roadAddress").asString() : node.get("jibunAddress").asString();

        return NaverPlace.builder()
                .title(title)  // 도로명 또는 지번 주소
                .mapX(node.get("x").asString())
                .mapY(node.get("y").asString())
                .category(null)
                .address(node.get("jibunAddress").asString())  // 지번 주소
                .roadAddress(node.get("roadAddress").asString())  // 도로명 주소
                .link(null)
                .description(null)
                .telephone(null)
                .build();
    }
}