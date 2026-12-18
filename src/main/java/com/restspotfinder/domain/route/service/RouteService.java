package com.restspotfinder.domain.route.service;

import com.restspotfinder.domain.apicount.service.ApiCountService;
import com.restspotfinder.domain.route.collection.Routes;
import com.restspotfinder.domain.route.controller.request.RouteRequestDTO;
import com.restspotfinder.domain.route.entity.NaverRoute;
import com.restspotfinder.domain.route.entity.Route;
import com.restspotfinder.domain.route.repository.RouteRepository;
import com.restspotfinder.domain.search.entity.Search;
import com.restspotfinder.domain.search.repository.SearchRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.restspotfinder.exception.BusinessException;
import com.restspotfinder.domain.route.error.RouteErrorCode;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RouteService {
    private final RouteRepository routeRepository;
    private final SearchRepository searchRepository;
    private final NaverRouteService naverRouteService;
    private final ApiCountService apiCountService;
    private final RouteRecorder routeRecorder;

    /**
     * 경로를 탐색하고 저장한다.
     * <p>
     * 이 메서드 자체는 트랜잭션이 아니다. 한도 카운터는 별도 트랜잭션으로 즉시 커밋되고,
     * 네이버 API 응답을 기다리는 동안에는 DB 커넥션이나 잠금을 쥐지 않는다.
     */
    public Routes create(RouteRequestDTO routeRequestDTO) {
        apiCountService.checkRouteSearchCount(LocalDate.now());

        List<NaverRoute> naverRouteList = naverRouteService.getRouteData(routeRequestDTO);

        return routeRecorder.record(routeRequestDTO, naverRouteList);
    }

    @Transactional(readOnly = true)
    public Route getOneById(long routeId){
        return routeRepository.findById(routeId)
                .orElseThrow(() -> new BusinessException(RouteErrorCode.NOT_FOUND));
    }

    /**
     * 이전에 검색한 경로를 다시 조회한다.
     * 보관 기한이 지나 삭제된 경로면 ROUTE_EXPIRED 를 던지므로, 클라이언트는 같은 출발·도착지로 다시 검색하면 된다.
     */
    @Transactional
    public Routes getListBySearchId(long searchId) {
        List<Route> routeList = routeRepository.findBySearchId(searchId);

        if (routeList.isEmpty()) {
            throw new BusinessException(RouteErrorCode.ROUTE_EXPIRED);
        }
        Routes routes = new Routes(routeList);

        // 새 검색(route)과 구분되도록 다시 보기(recent)로 기록한다
        searchRepository.save(Search.fromRecent(routes));

        return routes;
    }
}
