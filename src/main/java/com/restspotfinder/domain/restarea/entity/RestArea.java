package com.restspotfinder.domain.restarea.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import tools.jackson.databind.JsonNode;
import com.restspotfinder.domain.route.geo.ExpresswayRanges;
import com.restspotfinder.domain.route.geo.RoutePath;
import com.restspotfinder.domain.fuel.entity.FuelStation;
import jakarta.persistence.*;
import lombok.*;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;



@Entity
@Getter
@Builder
@ToString
@NoArgsConstructor
@AllArgsConstructor
public class RestArea {
    public static final String BOTH_DIRECTIONS = "양방향";
    /** 경로 진행 방위각과 진입 방위각의 허용 오차(도) */
    public static final double MAX_HEADING_DIFFERENCE = 60;
    public static final String ROAD_TYPE_EXPRESSWAY = "고속도로";
    public static final String ROAD_TYPE_GENERAL = "일반도로";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long restAreaId;
    private String name; // "휴게소명"
    private String routeName; // "도로노선명"
    private String routeDirection; // "도로노선방향"
    @JsonIgnore
    @Column(columnDefinition = "geometry(Point, 4326)")
    private Point point;
    private double latitude; // "위도"
    private double longitude; // "경도"
    private String type; // "휴게소종류"
    private String operatingStartTime; // "휴게소운영시작시각"
    private String operatingEndTime; // "휴게소운영종료시각"
    private int parkingSpaceCount; // "주차면수"
    private Boolean isMaintenanceAvailable; // "경정비가능여부"
    private Boolean hasGasStation; // "주유소유무"
    private Boolean hasLpgChargingStation; // "LPG충전소유무"
    private Boolean hasElectricChargingStation; // "전기차충전소유무"
    private Boolean isBusTransferAvailable; // "버스환승가능여부"
    private Boolean isRestArea; // "쉼터유무"
    private Boolean hasRestroom; // "화장실유무"
    private Boolean hasPharmacy; // "약국유무"
    private Boolean hasNursingRoom; // "수유실유무"
    private Boolean hasStore; // "매점유무"
    private Boolean hasRestaurant; // "음식점유무"
    private String otherFacilities; // "기타편의시설"
    private String representativeFood; // "휴게소대표음식명"
    private String phoneNumber; // "휴게소전화번호"

    @Setter
    private Integer weight; // 방향 판단 가중치
    private String naverMapUrl; // 매칭되는 네이버 맵 페이지 URL

    private String mainImg; // 네이버맵 대표 이미지 src
    /**
     * 이 휴게소에 진입할 수 있는 차량의 진행 방위각 (0 = 북, 90 = 동, 시계 방향).
     * 양방향 휴게소이거나 아직 지정하지 않았으면 null.
     */
    private Integer accessBearing;
    /** 휴게소가 붙은 도로: '고속도로' | '일반도로'(국도·지방도 등). 비어 있으면 도로 종류로 거르지 않는다 */
    private String roadType;
    
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fuelId", referencedColumnName = "serviceAreaCode", insertable = false, updatable = false)
    private FuelStation fuelStation;

    /**
     * 경로의 한 통과(pass)에서 이 휴게소로 진입할 수 있는지 판별한다.
     * <ol>
     *     <li>양방향 휴게소는 진행 방향과 무관하게 진입 가능</li>
     *     <li>진입 방위각(accessBearing)이 있으면 경로의 진행 방위각과 비교</li>
     *     <li>방위각이 아직 없는 휴게소는 우측통행 기준으로 진행 방향 오른쪽에 있을 때만 진입 가능</li>
     * </ol>
     */
    public boolean isAccessibleFrom(RoutePath.Pass pass) {
        if (BOTH_DIRECTIONS.equals(routeDirection)) {
            return true;
        }
        if (accessBearing != null) {
            return RoutePath.headingDifference(pass.headingDegrees(), accessBearing) <= MAX_HEADING_DIFFERENCE;
        }
        return pass.onRightSide();
    }

    /**
     * 경로가 이 휴게소 옆을 지날 때 달리는 도로가 휴게소의 도로 종류와 맞는지 판별한다.
     * 고속도로를 달리는 중에는 옆 국도 휴게소에, 국도를 달리는 중에는 옆 고속도로 휴게소에 들어갈 수 없다.
     * 경로나 휴게소에 도로 종류 정보가 없으면 거르지 않는다.
     */
    public boolean fitsRoad(RoutePath.Pass pass, ExpresswayRanges.Spans expressways) {
        if (ROAD_TYPE_EXPRESSWAY.equals(roadType)) {
            return !expressways.clearlyOffExpressway(pass.offsetMeters());
        }
        if (ROAD_TYPE_GENERAL.equals(roadType)) {
            return !expressways.clearlyOnExpressway(pass.offsetMeters());
        }
        return true;
    }

    public static RestArea from(JsonNode node) {
        GeometryFactory geometryFactory = new GeometryFactory();
        double xValue = node.get("경도").asDouble(0);
        double yValue = node.get("위도").asDouble(0);
        Point point = geometryFactory.createPoint(new Coordinate(xValue, yValue));
        return RestArea.builder()
                .name(node.get("휴게소명").asString("")) // 기본값으로 "" 사용
                .routeName(node.get("도로노선명").asString(""))
                .routeDirection(node.get("도로노선방향").asString(""))
                .point(point)
                .latitude(node.get("위도").asDouble(0)) // 기본값으로 0 사용
                .longitude(node.get("경도").asDouble(0))
                .type(node.get("휴게소종류").asString(""))
                .operatingStartTime(node.get("휴게소운영시작시각").asString(""))
                .operatingEndTime(node.get("휴게소운영종료시각").asString(""))
                .parkingSpaceCount(node.get("주차면수").asInt(0))
                .isMaintenanceAvailable("Y".equals(node.get("경정비가능여부").asString(null)))
                .hasGasStation("Y".equals(node.get("주유소유무").asString(null)))
                .hasLpgChargingStation("Y".equals(node.get("LPG충전소유무").asString(null)))
                .hasElectricChargingStation("Y".equals(node.get("전기차충전소유무").asString(null)))
                .isBusTransferAvailable("Y".equals(node.get("버스환승가능여부").asString(null)))
                .isRestArea("Y".equals(node.get("쉼터유무").asString(null)))
                .hasRestroom("Y".equals(node.get("화장실유무").asString(null)))
                .hasPharmacy("Y".equals(node.get("약국유무").asString(null)))
                .hasNursingRoom("Y".equals(node.get("수유실유무").asString(null)))
                .hasStore("Y".equals(node.get("매점유무").asString(null)))
                .hasRestaurant("Y".equals(node.get("음식점유무").asString(null)))
                .otherFacilities(node.get("기타편의시설").asString(""))
                .representativeFood(node.get("휴게소대표음식명").asString(""))
                .phoneNumber(node.get("휴게소전화번호").asString(""))
                .build();
    }
}
