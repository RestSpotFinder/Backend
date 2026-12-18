package com.restspotfinder.apicount;

import com.restspotfinder.domain.apicount.entity.RouteSearchCount;
import com.restspotfinder.domain.apicount.error.ApiCountErrorCode;
import com.restspotfinder.domain.apicount.repository.AddressSearchCountRepository;
import com.restspotfinder.domain.apicount.repository.PlaceSearchCountRepository;
import com.restspotfinder.domain.apicount.repository.RouteSearchCountRepository;
import com.restspotfinder.domain.apicount.service.ApiCountService;
import com.restspotfinder.exception.BusinessException;
import com.restspotfinder.support.PostgisTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(ApiCountService.class)
@TestPropertySource(properties = {
        "api-limit.route-monthly=10",
        "api-limit.place-daily=3",
        "api-limit.address-daily=2"
})
class ApiCountServiceTest extends PostgisTestSupport {
    @Autowired
    private ApiCountService apiCountService;
    @Autowired
    private RouteSearchCountRepository routeSearchCountRepository;
    @Autowired
    private PlaceSearchCountRepository placeSearchCountRepository;
    @Autowired
    private AddressSearchCountRepository addressSearchCountRepository;

    @BeforeEach
    void clear() {
        routeSearchCountRepository.deleteAll();
        placeSearchCountRepository.deleteAll();
        addressSearchCountRepository.deleteAll();
    }

    @Test
    @DisplayName("그 달의 첫 경로 검색이면 카운터 행을 만들고 1로 시작한다")
    void createsRowOnFirstCall() {
        apiCountService.checkRouteSearchCount(LocalDate.of(2026, 12, 17));

        RouteSearchCount count = routeSearchCountRepository.findById(LocalDate.of(2026, 12, 1)).orElseThrow();
        assertThat(count.getNaverCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("경로 검색 횟수는 월 단위로 누적되고 달이 바뀌면 새로 센다")
    void countsPerMonth() {
        apiCountService.checkRouteSearchCount(LocalDate.of(2026, 12, 17));
        apiCountService.checkRouteSearchCount(LocalDate.of(2026, 12, 31));
        apiCountService.checkRouteSearchCount(LocalDate.of(2027, 1, 1));

        assertThat(routeSearchCountRepository.findById(LocalDate.of(2026, 12, 1)).orElseThrow().getNaverCount()).isEqualTo(2);
        assertThat(routeSearchCountRepository.findById(LocalDate.of(2027, 1, 1)).orElseThrow().getNaverCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("한도에 도달하면 예외를 던지고 카운터는 더 오르지 않는다")
    void rejectsOverLimit() {
        LocalDate today = LocalDate.of(2026, 12, 17);
        for (int i = 0; i < 3; i++) {
            apiCountService.checkPlaceSearchCount(today);
        }

        assertThatThrownBy(() -> apiCountService.checkPlaceSearchCount(today))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode())
                        .isEqualTo(ApiCountErrorCode.PLACE_API_CALL_LIMIT_EXCEEDED));
        assertThat(placeSearchCountRepository.findById(today).orElseThrow().getNaverCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("주소 검색도 일일 한도를 넘으면 거부한다")
    void addressLimit() {
        LocalDate today = LocalDate.of(2026, 12, 17);
        apiCountService.checkAddressSearchCount(today);
        apiCountService.checkAddressSearchCount(today);

        assertThatThrownBy(() -> apiCountService.checkAddressSearchCount(today))
                .isInstanceOf(BusinessException.class);
        assertThat(addressSearchCountRepository.findById(today).orElseThrow().getNaverCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("동시에 30건이 들어와도 한도(10건)만큼만 통과하고 카운터가 정확히 맞는다")
    void concurrentCallsRespectLimit() throws Exception {
        int threads = 30;
        LocalDate today = LocalDate.of(2026, 12, 17);
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            results.add(executor.submit(() -> {
                start.await();
                try {
                    apiCountService.checkRouteSearchCount(today);
                    return true;
                } catch (BusinessException e) {
                    return false;
                }
            }));
        }
        start.countDown();

        int passed = 0;
        for (Future<Boolean> result : results) {
            if (result.get(20, TimeUnit.SECONDS)) {
                passed++;
            }
        }
        executor.shutdown();

        assertThat(passed).isEqualTo(10);
        assertThat(routeSearchCountRepository.findById(LocalDate.of(2026, 12, 1)).orElseThrow().getNaverCount()).isEqualTo(10);
    }
}
