package com.restspotfinder.domain.fuel.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.time.LocalDateTime;

@Entity
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FuelStation {

    /**
     * 마지막으로 API 응답에 들어 있던 때로부터 이만큼 지나면 가격을 믿지 않는다.
     * 하루 한 번 갱신이 한두 번 빠지는 건 견디고, API 에서 사라진 주유소는 사흘 안에 걸러낸다.
     */
    public static final Duration STALE_AFTER = Duration.ofDays(3);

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
    private LocalDateTime updatedAt; // 마지막으로 API 응답에 들어 있던 갱신 시각

    /** 이번 갱신의 API 응답에 들어 있었음을 기록한다 */
    public void markUpdated(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    /** now 기준으로 가격을 보여줘도 되는지. 갱신 기록이 없거나 STALE_AFTER 보다 오래됐으면 false */
    public boolean isFresh(LocalDateTime now) {
        return updatedAt != null && !updatedAt.isBefore(now.minus(STALE_AFTER));
    }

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
