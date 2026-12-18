package com.restspotfinder.domain.sleeparea.service;

import com.restspotfinder.domain.route.entity.Route;
import com.restspotfinder.domain.route.geo.RoutePath;
import com.restspotfinder.domain.route.service.RouteService;
import com.restspotfinder.domain.sleeparea.dto.SleepAreaResponse;
import com.restspotfinder.domain.sleeparea.locator.SleepAreaLocator;
import com.restspotfinder.domain.sleeparea.repository.SleepAreaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SleepAreaService {
    private final SleepAreaRepository sleepAreaRepository;
    private final SleepAreaLocator sleepAreaLocator;
    private final RouteService routeService;

    /** 경로에서 진입 가능한 졸음쉼터를 진행 순서대로 돌려준다 */
    @Transactional(readOnly = true)
    public List<SleepAreaResponse> getSleepAreasOnRoute(long routeId) {
        Route route = routeService.getOneById(routeId);
        RoutePath path = RoutePath.from(route.getLineString());

        return sleepAreaLocator.locate(path, route.getExpresswaySpans(path), sleepAreaRepository.findByDirectionConfirmedTrue()).stream()
                .map(onRoute -> SleepAreaResponse.of(onRoute, path.lengthMeters(), route.getDurationMillis()))
                .toList();
    }
}
