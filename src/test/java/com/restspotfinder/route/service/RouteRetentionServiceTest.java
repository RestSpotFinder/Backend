package com.restspotfinder.route.service;

import com.restspotfinder.domain.route.entity.Route;
import com.restspotfinder.domain.route.enums.RouteOption;
import com.restspotfinder.domain.route.repository.RouteRepository;
import com.restspotfinder.domain.route.service.RouteRetentionService;
import com.restspotfinder.support.PostgisTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

@Import(RouteRetentionService.class)
@TestPropertySource(properties = "route.retention-days=30")
class RouteRetentionServiceTest extends PostgisTestSupport {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 17, 4, 0);

    @Autowired
    private RouteRetentionService routeRetentionService;
    @Autowired
    private RouteRepository routeRepository;

    @BeforeEach
    void clear() {
        routeRepository.deleteAll();
    }

    @Test
    @DisplayName("보관 기한(30일)이 지난 경로만 지운다")
    void deletesOnlyExpired() {
        Route expired = routeRepository.save(route(NOW.minusDays(31)));
        Route boundary = routeRepository.save(route(NOW.minusDays(30).plusMinutes(1)));
        Route recent = routeRepository.save(route(NOW.minusDays(1)));

        int deleted = routeRetentionService.deleteExpired(NOW);

        assertThat(deleted).isEqualTo(1);
        assertThat(routeRepository.findById(expired.getRouteId())).isEmpty();
        assertThat(routeRepository.findById(boundary.getRouteId())).isPresent();
        assertThat(routeRepository.findById(recent.getRouteId())).isPresent();
    }

    @Test
    @DisplayName("보관 기한을 설정하지 않으면(0) 아무것도 지우지 않는다")
    void disabledByDefault() {
        RouteRepository repository = mock(RouteRepository.class);

        int deleted = new RouteRetentionService(repository, 0).deleteExpired(NOW);

        assertThat(deleted).isZero();
        verifyNoInteractions(repository);
    }

    private static Route route(LocalDateTime createdDate) {
        return Route.builder()
                .routeOption(RouteOption.optimal)
                .createdDate(createdDate)
                .lineString(new GeometryFactory().createLineString(new Coordinate[]{
                        new Coordinate(127.0, 36.0), new Coordinate(127.0, 36.1)}))
                .build();
    }
}
