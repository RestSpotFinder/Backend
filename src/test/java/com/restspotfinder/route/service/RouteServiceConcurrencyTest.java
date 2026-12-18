package com.restspotfinder.route.service;

import com.restspotfinder.domain.apicount.repository.RouteSearchCountRepository;
import com.restspotfinder.domain.apicount.service.ApiCountService;
import com.restspotfinder.domain.route.collection.Routes;
import com.restspotfinder.domain.route.controller.request.RouteRequestDTO;
import com.restspotfinder.domain.route.entity.NaverRoute;
import com.restspotfinder.domain.route.entity.Route;
import com.restspotfinder.domain.route.enums.RouteOption;
import com.restspotfinder.domain.route.repository.RouteRepository;
import com.restspotfinder.domain.route.service.NaverRouteService;
import com.restspotfinder.domain.route.service.RouteRecorder;
import com.restspotfinder.domain.route.service.RouteService;
import com.restspotfinder.domain.search.repository.SearchRepository;
import com.restspotfinder.support.PostgisTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

@Import({RouteService.class, RouteRecorder.class, ApiCountService.class})
class RouteServiceConcurrencyTest extends PostgisTestSupport {
    private static final int CONCURRENT_SEARCHES = 5;

    @Autowired
    private RouteService routeService;
    @Autowired
    private RouteRepository routeRepository;
    @Autowired
    private SearchRepository searchRepository;
    @Autowired
    private RouteSearchCountRepository routeSearchCountRepository;
    @MockitoBean
    private NaverRouteService naverRouteService;

    @BeforeEach
    void clear() {
        routeRepository.deleteAll();
        searchRepository.deleteAll();
        routeSearchCountRepository.deleteAll();
    }

    @Test
    @DisplayName("경로 검색 여러 건이 네이버 API 응답을 동시에 기다릴 수 있다 (카운터 잠금으로 직렬화되지 않는다)")
    void searchesRunConcurrently() throws Exception {
        // 모든 요청이 네이버 호출 구간에 함께 들어와야만 풀리는 래치.
        // 한 요청이 카운터 잠금을 쥔 채 외부 호출을 기다리면 나머지가 못 들어와 타임아웃으로 실패한다.
        CountDownLatch allInsideNaverCall = new CountDownLatch(CONCURRENT_SEARCHES);
        given(naverRouteService.getRouteData(any())).willAnswer(invocation -> {
            allInsideNaverCall.countDown();
            if (!allInsideNaverCall.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("경로 검색이 직렬로 처리되고 있습니다.");
            }
            return List.of(naverRoute());
        });

        ExecutorService executor = Executors.newFixedThreadPool(CONCURRENT_SEARCHES);
        List<Future<Routes>> results = new ArrayList<>();
        for (int i = 0; i < CONCURRENT_SEARCHES; i++) {
            results.add(executor.submit(() -> routeService.create(request())));
        }
        for (Future<Routes> result : results) {
            assertThat(result.get(30, TimeUnit.SECONDS).routeList()).hasSize(1);
        }
        executor.shutdown();

        assertThat(searchRepository.count()).isEqualTo(CONCURRENT_SEARCHES);
        assertThat(routeRepository.count()).isEqualTo(CONCURRENT_SEARCHES);
        assertThat(routeSearchCountRepository.findById(LocalDate.now().withDayOfMonth(1)).orElseThrow().getNaverCount())
                .isEqualTo(CONCURRENT_SEARCHES);
    }

    @Test
    @DisplayName("저장한 경로는 좌표와 출발·도착 정보를 그대로 다시 읽을 수 있다")
    void persistsRoute() {
        given(naverRouteService.getRouteData(any())).willReturn(List.of(naverRoute()));

        Routes routes = routeService.create(request());

        Route saved = routeRepository.findById(routes.routeList().get(0).getRouteId()).orElseThrow();
        assertThat(saved.getLineString().getNumPoints()).isEqualTo(3);
        assertThat(saved.getStartName()).isEqualTo("서울특별시청");
        assertThat(saved.getGoalName()).isEqualTo("부산광역시청");
        assertThat(saved.getRouteOption()).isEqualTo(RouteOption.optimal);
        assertThat(routeRepository.findBySearchId(saved.getSearchId())).hasSize(1);
    }

    private static RouteRequestDTO request() {
        RouteRequestDTO request = new RouteRequestDTO();
        request.setStart("126.977969,37.566535");
        request.setStartName("서울특별시청");
        request.setGoal("129.075642,35.179554");
        request.setGoalName("부산광역시청");
        return request;
    }

    private static NaverRoute naverRoute() {
        return NaverRoute.builder()
                .option(RouteOption.optimal)
                .distance("396015")
                .duration("15000000")
                .tollFare("20000")
                .fuelPrice("45000")
                .path(new Coordinate[]{
                        new Coordinate(126.977969, 37.566535),
                        new Coordinate(127.5, 36.5),
                        new Coordinate(129.075642, 35.179554)})
                .build();
    }
}
