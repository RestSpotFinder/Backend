package com.restspotfinder.domain.restarea.service.impl;

import com.restspotfinder.domain.fuel.entity.FuelUpdateHistory;
import com.restspotfinder.domain.fuel.error.FuelErrorCode;
import com.restspotfinder.domain.restarea.entity.RestArea;
import com.restspotfinder.domain.restarea.locator.RestAreaLocator;
import com.restspotfinder.domain.restarea.locator.RestAreaOnRoute;
import com.restspotfinder.domain.route.geo.RoutePath;
import com.restspotfinder.domain.restarea.repository.RestAreaRepository;
import com.restspotfinder.domain.restarea.dto.RestAreaResponse;
import com.restspotfinder.domain.restarea.dto.RestAreaDetailResponse;
import com.restspotfinder.domain.restarea.service.RestAreaService;
import com.restspotfinder.domain.fuel.repository.FuelUpdateHistoryRepository;
import com.restspotfinder.domain.route.entity.Route;
import com.restspotfinder.domain.route.repository.RouteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.restspotfinder.exception.BusinessException;
import com.restspotfinder.domain.restarea.error.RestAreaErrorCode;
import com.restspotfinder.domain.route.error.RouteErrorCode;

import java.util.List;
import java.util.stream.IntStream;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RestAreaServiceImpl implements RestAreaService {
    private final RestAreaRepository restAreaRepository;
    private final RouteRepository routeRepository;
    private final FuelUpdateHistoryRepository fuelUpdateHistoryRepository;
    private final RestAreaLocator restAreaLocator;

    @Override
    public RestAreaDetailResponse getDetailById(long restAreaId) {
        RestArea restArea = restAreaRepository.findByIdWithFuelStation(restAreaId)
                .orElseThrow(() -> new BusinessException(RestAreaErrorCode.NOT_FOUND));

        FuelUpdateHistory fuelUpdateHistory = fuelUpdateHistoryRepository.findFirstByIsSuccessTrueOrderByUpdateStartedAtDesc()
                .orElseThrow(() -> new BusinessException(FuelErrorCode.NOT_FOUND));

        return RestAreaDetailResponse.of(restArea, fuelUpdateHistory.getUpdateStartedAt());
    }

    @Override
    public List<RestAreaResponse> getRestAreasWithPointCounts(long routeId) {
        Route route = routeRepository.findById(routeId)
                .orElseThrow(() -> new BusinessException(RouteErrorCode.NOT_FOUND));

        RoutePath path = RoutePath.from(route.getLineString());
        List<RestAreaOnRoute> located = restAreaLocator.locate(path, route.getExpresswaySpans(path), restAreaRepository.findAll());

        return IntStream.range(0, located.size())
                .mapToObj(i -> {
                    RestAreaOnRoute current = located.get(i);
                    // 마지막 휴게소가 아니면 다음 휴게소까지 경로를 따라 잰 거리
                    Double metersToNext = i < located.size() - 1
                            ? located.get(i + 1).offsetMeters() - current.offsetMeters()
                            : null;

                    return RestAreaResponse.of(current, metersToNext, path.lengthMeters(), route.getDurationMillis());
                })
                .toList();
    }
}
