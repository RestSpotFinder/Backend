package com.restspotfinder.domain.route.service;

import com.restspotfinder.domain.route.collection.Routes;
import com.restspotfinder.domain.route.controller.request.RouteRequestDTO;
import com.restspotfinder.domain.route.entity.NaverRoute;
import com.restspotfinder.domain.route.entity.Route;
import com.restspotfinder.domain.route.repository.RouteRepository;
import com.restspotfinder.domain.search.entity.Search;
import com.restspotfinder.domain.search.repository.SearchRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 탐색한 경로를 저장한다.
 * 외부 API 호출과 분리해 저장 구간만 트랜잭션으로 묶기 위한 컴포넌트다.
 */
@Component
@RequiredArgsConstructor
public class RouteRecorder {
    private final RouteRepository routeRepository;
    private final SearchRepository searchRepository;

    @Transactional
    public Routes record(RouteRequestDTO routeRequestDTO, List<NaverRoute> naverRouteList) {
        Search search = searchRepository.save(Search.fromRequestDTO(routeRequestDTO));
        List<Route> routeList = Route.fromList(naverRouteList, search.getSearchId(), routeRequestDTO);

        return new Routes(routeRepository.saveAll(routeList));
    }
}
