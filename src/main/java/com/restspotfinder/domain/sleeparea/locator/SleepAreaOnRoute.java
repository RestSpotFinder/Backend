package com.restspotfinder.domain.sleeparea.locator;

import com.restspotfinder.domain.sleeparea.domain.SleepArea;

/**
 * 경로 위에서 진입 가능한 졸음쉼터 한 곳.
 *
 * @param sleepArea     졸음쉼터
 * @param offsetMeters  출발지부터 졸음쉼터 진입 지점까지 경로를 따라 잰 거리
 */
public record SleepAreaOnRoute(SleepArea sleepArea, double offsetMeters) {
}
