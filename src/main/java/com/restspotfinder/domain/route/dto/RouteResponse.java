package com.restspotfinder.domain.route.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.restspotfinder.domain.route.enums.PathFormat;
import com.restspotfinder.domain.route.geo.PolylineCodec;
import org.locationtech.jts.geom.Coordinate;
import com.restspotfinder.domain.route.collection.Routes;
import com.restspotfinder.domain.route.entity.Route;
import com.restspotfinder.domain.route.enums.RouteOption;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RouteResponse {
    @Schema(description = "검색 고유 ID")
    private Long searchId;
    @Schema(description = "경로 고유 ID")
    private Long routeId;
    @Schema(description = "경로 탐색 옵션", enumAsRef = true)
    private RouteOption routeOption;
    @Schema(description = "경로 탐색 옵션 문구")
    private String optionText;
    @Schema(description = "총 거리 [단위: meter]")
    private String distance;
    @Schema(description = "예상 시간 [단위: ms]")
    private String duration;
    @Schema(description = "통행료 [단위: 원]")
    private String tollFare; // 통행료
    @Schema(description = "연료비 [단위: 원]")
    private String fuelPrice; // 연료비
    @Schema(description = "경로 조회 날짜")
    private LocalDateTime createdDate;
    @Schema(description = "경로 Path. pathFormat=coordinates(기본값) 일 때만 내려간다")
    private List<CoordinateResponse> coordinates;
    @Schema(description = "경로 Path (Encoded Polyline, 정밀도 5). pathFormat=polyline 일 때만 내려간다")
    private String polyline;

    public static RouteResponse from(Route route, PathFormat pathFormat) {
        Coordinate[] path = route.getLineString().getCoordinates();
        return RouteResponse.builder()
                .routeId(route.getRouteId())
                .searchId(route.getSearchId())
                .distance(route.getDistance())
                .duration(route.getDuration())
                .tollFare(route.getTollFare())
                .fuelPrice(route.getFuelPrice())
                .routeOption(route.getRouteOption())
                .optionText(route.getRouteOption().getDesc())
                .createdDate(route.getCreatedDate())
                .coordinates(pathFormat == PathFormat.polyline ? null : CoordinateResponse.fromArray(path))
                .polyline(pathFormat == PathFormat.polyline ? PolylineCodec.encode(path) : null)
                .build();
    }

    public static List<RouteResponse> fromRoutes(Routes routes, PathFormat pathFormat) {
        return routes.routeList().stream().map(route -> RouteResponse.from(route, pathFormat)).toList();
    }
}
