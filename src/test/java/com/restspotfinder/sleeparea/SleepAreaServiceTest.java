package com.restspotfinder.sleeparea;

import com.restspotfinder.domain.route.entity.Route;
import com.restspotfinder.domain.route.service.RouteService;
import com.restspotfinder.domain.sleeparea.domain.SleepArea;
import com.restspotfinder.domain.sleeparea.dto.SleepAreaResponse;
import com.restspotfinder.domain.sleeparea.locator.SleepAreaLocator;
import com.restspotfinder.domain.sleeparea.repository.SleepAreaRepository;
import com.restspotfinder.domain.sleeparea.service.SleepAreaService;
import com.restspotfinder.support.Geo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class SleepAreaServiceTest {
    private static final long ROUTE_ID = 1L;

    @Mock
    private SleepAreaRepository sleepAreaRepository;
    @Mock
    private RouteService routeService;

    private SleepAreaService sleepAreaService;

    @BeforeEach
    void setUp() {
        sleepAreaService = new SleepAreaService(sleepAreaRepository, new SleepAreaLocator(), routeService);
    }

    @Test
    @DisplayName("경로 순서대로 졸음쉼터를 돌려주고 출발지부터의 거리와 예상 시간을 채운다")
    void sleepAreasOnRoute() {
        given(routeService.getOneById(ROUTE_ID)).willReturn(northboundRoute("3600000", null));
        given(sleepAreaRepository.findByDirectionConfirmedTrue()).willReturn(List.of(
                sleepArea(2L, "둘째", 0, 60_000, SleepArea.EXPRESSWAY_ROUTE_TYPE),
                sleepArea(1L, "첫째", 0, 20_000, SleepArea.EXPRESSWAY_ROUTE_TYPE),
                sleepArea(3L, "반대편", 180, 40_000, SleepArea.EXPRESSWAY_ROUTE_TYPE)));

        List<SleepAreaResponse> responses = sleepAreaService.getSleepAreasOnRoute(ROUTE_ID);

        assertThat(responses).extracting(SleepAreaResponse::getName).containsExactly("첫째", "둘째");
        assertThat(responses.get(0).getDistanceFromStart()).isCloseTo(20.0, within(0.2));
        assertThat(responses.get(0).getMinutesFromStart()).isEqualTo(12);
    }

    @Test
    @DisplayName("저장된 고속도로 구간 밖(국도)을 지날 때는 고속국도 졸음쉼터를 빼고, 미분류는 남긴다")
    void usesStoredExpresswayRanges() {
        // 꼭짓점이 500m 간격: 인덱스 20 = 10km, 120 = 60km. 60km 이후는 국도
        given(routeService.getOneById(ROUTE_ID)).willReturn(northboundRoute("3600000", "20-120"));
        given(sleepAreaRepository.findByDirectionConfirmedTrue()).willReturn(List.of(
                sleepArea(1L, "고속구간", 0, 30_000, SleepArea.EXPRESSWAY_ROUTE_TYPE),
                sleepArea(2L, "국도옆고속국도쉼터", 0, 80_000, SleepArea.EXPRESSWAY_ROUTE_TYPE),
                sleepArea(3L, "미분류쉼터", 0, 85_000, "미분류")));

        assertThat(sleepAreaService.getSleepAreasOnRoute(ROUTE_ID)).extracting(SleepAreaResponse::getName)
                .containsExactly("고속구간", "미분류쉼터");
    }

    private static Route northboundRoute(String durationMs, String expresswayRanges) {
        double lengthMeters = 100_000;
        int steps = 200;
        Coordinate[] coordinates = new Coordinate[steps + 1];
        for (int i = 0; i <= steps; i++) {
            double[] latLng = Geo.at(0, lengthMeters * i / steps);
            coordinates[i] = new Coordinate(latLng[1], latLng[0]);
        }
        return Route.builder()
                .routeId(ROUTE_ID)
                .duration(durationMs)
                .lineString(new GeometryFactory().createLineString(coordinates))
                .expresswayRanges(expresswayRanges)
                .build();
    }

    private static SleepArea sleepArea(long id, String name, int accessBearing, double northMeters, String routeType) {
        double[] latLng = Geo.at(30, northMeters);
        return SleepArea.builder()
                .sleepAreaId(id)
                .sleepAreaName(name)
                .routeType(routeType)
                .accessBearing(accessBearing)
                .directionConfirmed(true)
                .latitude(latLng[0])
                .longitude(latLng[1])
                .build();
    }
}
