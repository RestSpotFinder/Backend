package com.restspotfinder.domain.sleeparea.dto;

import com.restspotfinder.domain.sleeparea.domain.SleepArea;
import com.restspotfinder.domain.sleeparea.locator.SleepAreaOnRoute;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class SleepAreaResponse {
    private Long sleepAreaId;
    @Schema(description = "졸음쉼터명")
    private String name;
    @Schema(description = "노선명")
    private String routeName;
    @Schema(description = "노선 방향 (예: 서울기점 + 부산종점)")
    private String routeDirection;
    private double latitude;
    private double longitude;
    @Schema(description = "주차면수")
    private int parkingSpaceCount;
    @Schema(description = "화장실 유무")
    private boolean hasRestroom;
    @Schema(description = "출발지부터의 거리 (km, 소수 첫째 자리)")
    private double distanceFromStart;
    @Schema(description = "출발지부터 예상 소요 시간 (분). 경로 소요 시간을 거리 비율로 나눈 추정값이며, 알 수 없으면 null")
    private Integer minutesFromStart;

    public static SleepAreaResponse of(SleepAreaOnRoute onRoute, double routeLengthMeters, Long routeDurationMillis) {
        SleepArea sleepArea = onRoute.sleepArea();
        return SleepAreaResponse.builder()
                .sleepAreaId(sleepArea.getSleepAreaId())
                .name(sleepArea.getSleepAreaName())
                .routeName(sleepArea.getRouteName())
                .routeDirection(sleepArea.getRouteDirection())
                .latitude(sleepArea.getLatitude())
                .longitude(sleepArea.getLongitude())
                .parkingSpaceCount(sleepArea.getParkingSpaceCount())
                .hasRestroom(Boolean.TRUE.equals(sleepArea.getHasRestroom()))
                .distanceFromStart(Math.round(onRoute.offsetMeters() / 100.0) / 10.0)
                .minutesFromStart(estimateMinutes(onRoute.offsetMeters(), routeLengthMeters, routeDurationMillis))
                .build();
    }

    private static Integer estimateMinutes(double offsetMeters, double routeLengthMeters, Long routeDurationMillis) {
        if (routeDurationMillis == null || routeLengthMeters <= 0) {
            return null;
        }
        return (int) Math.round(routeDurationMillis * (offsetMeters / routeLengthMeters) / 60_000.0);
    }
}
