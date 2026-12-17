package com.restspotfinder.domain.fuel.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import tools.jackson.databind.JsonNode;

@Entity
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FuelStation {

    @Id
    private String serviceAreaCode; // 영업부대시설코드

    private String serviceAreaName; // 주유소명
    private String routeName; // 노선명
    private String direction; // 방향
    private String gasolinePrice; // 휘발유가격
    private String diselPrice; // 경유가격
    private String lpgPrice; // LPG가격
    private String oilCompany;
    private String telNo; // 전화번호
    private String svarAddr; // 휴게소주소

    public static FuelStation from(JsonNode node) {
        return FuelStation.builder()
                .serviceAreaCode(node.path("serviceAreaCode").asString())
                .serviceAreaName(node.path("serviceAreaName").asString())
                .routeName(node.path("routeName").asString())
                .direction(node.path("direction").asString())
                .gasolinePrice(node.path("gasolinePrice").asString())
                .diselPrice(node.path("diselPrice").asString())
                .lpgPrice(node.path("lpgPrice").asString())
                .oilCompany(node.path("oilCompany").asString())
                .telNo(node.path("telNo").asString())
                .svarAddr(node.path("svarAddr").asString())
                .build();
    }
}
