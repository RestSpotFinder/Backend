package com.restspotfinder.domain.restarea.locator;

import com.restspotfinder.domain.restarea.entity.RestArea;

/**
 * 경로 위에서 진입 가능한 휴게소 한 곳.
 *
 * @param restArea                 휴게소
 * @param offsetMeters             출발지부터 휴게소 진입 지점까지 경로를 따라 잰 거리
 * @param distanceFromRouteMeters  경로와 휴게소 좌표 사이의 최단 거리
 */
public record RestAreaOnRoute(RestArea restArea, double offsetMeters, double distanceFromRouteMeters) {
}
