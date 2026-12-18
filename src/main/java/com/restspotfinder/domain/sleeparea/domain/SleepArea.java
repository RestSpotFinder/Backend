package com.restspotfinder.domain.sleeparea.domain;

import tools.jackson.databind.JsonNode;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import com.restspotfinder.domain.restarea.entity.RestArea;
import com.restspotfinder.domain.route.geo.ExpresswayRanges;
import com.restspotfinder.domain.route.geo.RoutePath;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Entity
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Builder
@ToString
public class SleepArea {
    /** 공공데이터 도로종류 중 고속도로 */
    public static final String EXPRESSWAY_ROUTE_TYPE = "고속국도";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long sleepAreaId;
    private String sleepAreaName; // "졸음쉼터명"
    private String stateName; // "시도명"
    private String cityName; // "시군구명"
    private String routeType; // "도로종류"
    private String routeName; // "도로노션명"
    private int routeNumber; // "도로노선번호"
    private String routeDirection; // "도로노션방향"
    private String address; // "소재지도로명주소"
    private String addressOld; // "소재지지번주소"
    private double latitude; // "위도"
    private double longitude; // "경도"
    private int parkingSpaceCount; // "주차면수"
    private Boolean hasRestroom; // "화장실유무"
    private String otherFacilities; // "기타편의시설"
    private String managementAgency; // "관리기관명"
    private String managementPhone; // "관리기관전화번호"
    private String dataDate; // "데이터기준일자"

    /** 이 졸음쉼터에 들어갈 수 있는 차량의 진행 방위각 (0=북, 90=동) */
    private Integer accessBearing;
    /** 방향 표기와 좌표가 서로 맞는지 확인된 곳만 true. false 인 곳은 경로별 조회에서 제외한다 */
    private boolean directionConfirmed;
    private String naverMapUrl; // 매칭되는 네이버 맵 페이지 URL

    /** 경로가 이 졸음쉼터 옆을 지나는 방향으로 진입할 수 있는지 판별한다 */
    public boolean isAccessibleFrom(RoutePath.Pass pass) {
        return directionConfirmed
                && accessBearing != null
                && RoutePath.headingDifference(pass.headingDegrees(), accessBearing) <= RestArea.MAX_HEADING_DIFFERENCE;
    }

    /**
     * 경로가 이 졸음쉼터 옆을 지날 때 달리는 도로가 맞는지 판별한다.
     * 도로종류가 '고속국도'인 곳은 고속도로를 달릴 때만 들어갈 수 있다. 그 밖의 값은 거르지 않는다.
     */
    public boolean fitsRoad(RoutePath.Pass pass, ExpresswayRanges.Spans expressways) {
        if (EXPRESSWAY_ROUTE_TYPE.equals(routeType)) {
            return !expressways.clearlyOffExpressway(pass.offsetMeters());
        }
        return true;
    }

    public static SleepArea from(JsonNode node) {
        double longitude = node.get("경도").asDouble(0);  // 기본값으로 0 사용
        double latitude = node.get("위도").asDouble(0);

        return SleepArea.builder()
                .sleepAreaName(node.get("졸음쉼터명").asString(""))
                .stateName(node.get("시도명").asString(""))
                .cityName(node.get("시군구명").asString(""))
                .routeType(node.get("도로종류").asString(""))
                .routeName(node.get("도로노선명").asString(""))
                .routeNumber(node.get("도로노선번호").asInt(0))
                .routeDirection(node.get("도로노선방향").asString(""))
                .address(node.get("소재지도로명주소").asString(""))
                .addressOld(node.get("소재지지번주소").asString(""))
                .latitude(latitude)
                .longitude(longitude)
                .parkingSpaceCount(node.get("주차면수").asInt(0))
                .hasRestroom("Y".equals(node.get("화장실유무").asString(null)))
                .otherFacilities(node.get("기타편의시설").asString(""))
                .managementAgency(node.get("관리기관명").asString(""))
                .managementPhone(node.get("관리기관전화번호").asString(""))
                .dataDate(node.get("데이터기준일자").asString(""))
                .build();
    }
}
