package com.restspotfinder.restarea.service;

import com.restspotfinder.domain.fuel.entity.FuelStation;
import com.restspotfinder.domain.restarea.dto.RestAreaDetailResponse;
import com.restspotfinder.domain.restarea.dto.RestAreaResponse;
import com.restspotfinder.domain.restarea.entity.RestArea;
import com.restspotfinder.domain.restarea.locator.RestAreaLocator;
import com.restspotfinder.domain.restarea.repository.RestAreaRepository;
import com.restspotfinder.domain.restarea.service.impl.RestAreaServiceImpl;
import com.restspotfinder.domain.route.entity.Route;
import com.restspotfinder.domain.route.repository.RouteRepository;
import com.restspotfinder.exception.BusinessException;
import com.restspotfinder.support.Geo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class RestAreaServiceTest {
    private static final long ROUTE_ID = 1L;

    @Mock
    private RestAreaRepository restAreaRepository;
    @Mock
    private RouteRepository routeRepository;

    private RestAreaServiceImpl restAreaService;

    @BeforeEach
    void setUp() {
        restAreaService = new RestAreaServiceImpl(restAreaRepository, routeRepository, new RestAreaLocator());
    }

    @Test
    @DisplayName("경로 순서대로 휴게소를 돌려주고 출발지·다음 휴게소까지의 거리와 예상 도착 시간을 채운다")
    void restAreasOnRoute() {
        // 정북으로 100km, 소요 시간 1시간(3,600,000ms)인 경로
        given(routeRepository.findById(ROUTE_ID)).willReturn(Optional.of(northboundRoute(100_000, "3600000")));
        given(restAreaRepository.findAll()).willReturn(List.of(
                restArea(2L, "두번째", "상행", 0, 120, 70_000),
                restArea(1L, "첫번째", "상행", 0, 120, 25_000),
                restArea(3L, "반대편", "하행", 180, -120, 50_000)));

        List<RestAreaResponse> responses = restAreaService.getRestAreasWithPointCounts(ROUTE_ID);

        assertThat(responses).extracting(RestAreaResponse::getName).containsExactly("첫번째", "두번째");

        RestAreaResponse first = responses.get(0);
        assertThat(first.getDistanceFromStart()).isCloseTo(25.0, within(0.2));
        assertThat(first.getNextRestAreaDistance()).isEqualTo(45);
        assertThat(first.getMinutesFromStart()).isEqualTo(15);

        RestAreaResponse last = responses.get(1);
        assertThat(last.getDistanceFromStart()).isCloseTo(70.0, within(0.2));
        assertThat(last.getNextRestAreaDistance()).isZero();
        assertThat(last.getMinutesFromStart()).isEqualTo(42);
    }

    @Test
    @DisplayName("소요 시간을 알 수 없는 경로는 예상 도착 시간을 비워 둔다")
    void unknownDuration() {
        given(routeRepository.findById(ROUTE_ID)).willReturn(Optional.of(northboundRoute(100_000, null)));
        given(restAreaRepository.findAll()).willReturn(List.of(restArea(1L, "첫번째", "상행", 0, 120, 25_000)));

        List<RestAreaResponse> responses = restAreaService.getRestAreasWithPointCounts(ROUTE_ID);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getMinutesFromStart()).isNull();
    }

    @Test
    @DisplayName("경로 근처에 휴게소가 없으면 빈 목록을 돌려준다")
    void noRestAreas() {
        given(routeRepository.findById(ROUTE_ID)).willReturn(Optional.of(northboundRoute(10_000, "600000")));
        given(restAreaRepository.findAll()).willReturn(List.of(restArea(1L, "먼곳", "상행", 0, 5_000, 5_000)));

        assertThat(restAreaService.getRestAreasWithPointCounts(ROUTE_ID)).isEmpty();
    }

    @Test
    @DisplayName("없는 경로를 조회하면 ROUTE_NOT_FOUND 예외를 던진다")
    void routeNotFound() {
        given(routeRepository.findById(ROUTE_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> restAreaService.getRestAreasWithPointCounts(ROUTE_ID))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode().getCode()).isEqualTo("ROUTE_NOT_FOUND"));
    }

    @Test
    @DisplayName("저장된 고속도로 구간으로 고속도로 옆 국도 휴게소를 빼고, 구간 정보가 없는 경로는 그대로 둔다")
    void usesStoredExpresswayRanges() {
        // 꼭짓점이 500m 간격이라 인덱스 20 = 10km, 180 = 90km: 10~90km 가 고속도로
        RestArea expressway = restArea(1L, "고속휴게소", "상행", 0, 120, 50_000, RestArea.ROAD_TYPE_EXPRESSWAY);
        RestArea besideExpressway = restArea(2L, "고속도로옆국도휴게소", RestArea.BOTH_DIRECTIONS, null, 200, 52_000, RestArea.ROAD_TYPE_GENERAL);
        RestArea afterExit = restArea(3L, "출구뒤국도휴게소", RestArea.BOTH_DIRECTIONS, null, 200, 95_000, RestArea.ROAD_TYPE_GENERAL);
        given(restAreaRepository.findAll()).willReturn(List.of(expressway, besideExpressway, afterExit));

        given(routeRepository.findById(ROUTE_ID)).willReturn(Optional.of(northboundRoute(100_000, "3600000", "20-180")));
        assertThat(restAreaService.getRestAreasWithPointCounts(ROUTE_ID)).extracting(RestAreaResponse::getName)
                .containsExactly("고속휴게소", "출구뒤국도휴게소");

        given(routeRepository.findById(ROUTE_ID)).willReturn(Optional.of(northboundRoute(100_000, "3600000", null)));
        assertThat(restAreaService.getRestAreasWithPointCounts(ROUTE_ID)).extracting(RestAreaResponse::getName)
                .containsExactly("고속휴게소", "고속도로옆국도휴게소", "출구뒤국도휴게소");
    }

    @Test
    @DisplayName("상세: 주유소가 연결되지 않은 휴게소도 갱신 이력과 상관없이 조회되고 기름값만 비어 있다")
    void detailWithoutFuelStation() {
        given(restAreaRepository.findByIdWithFuelStation(1L)).willReturn(Optional.of(restArea(1L, "첫번째", "상행", 0, 0, 0)));

        RestAreaDetailResponse detail = restAreaService.getDetailById(1L);

        assertThat(detail.getName()).isEqualTo("첫번째");
        assertThat(detail.getHasFuelData()).isFalse();
        assertThat(detail.getLastFuelUpdateDate()).isNull();
        assertThat(detail.getGasolinePrice()).isNull();
    }

    @Test
    @DisplayName("상세: 최근에 갱신된 주유소는 가격과 그 주유소의 갱신 시각을 보낸다")
    void detailWithFreshFuel() {
        LocalDateTime updatedAt = LocalDateTime.now().minusHours(5);
        givenDetail(fuelStation(updatedAt));

        RestAreaDetailResponse detail = restAreaService.getDetailById(1L);

        assertThat(detail.getHasFuelData()).isTrue();
        assertThat(detail.getLastFuelUpdateDate()).isEqualTo(updatedAt);
        assertThat(detail.getGasolinePrice()).isEqualTo("1,779원");
        assertThat(detail.getDieselPrice()).isEqualTo("1,782원");
        assertThat(detail.getLpgPrice()).isEqualTo("X");
    }

    @Test
    @DisplayName("상세: 3일 넘게 갱신되지 않았거나 갱신 기록이 없는 주유소는 가격을 숨긴다")
    void detailWithStaleFuel() {
        givenDetail(fuelStation(LocalDateTime.now().minus(FuelStation.STALE_AFTER).minusMinutes(1)));
        RestAreaDetailResponse stale = restAreaService.getDetailById(1L);

        givenDetail(fuelStation(null));
        RestAreaDetailResponse neverUpdated = restAreaService.getDetailById(1L);

        for (RestAreaDetailResponse detail : List.of(stale, neverUpdated)) {
            assertThat(detail.getHasFuelData()).isFalse();
            assertThat(detail.getLastFuelUpdateDate()).isNull();
            assertThat(detail.getGasolinePrice()).isNull();
            assertThat(detail.getDieselPrice()).isNull();
            assertThat(detail.getLpgPrice()).isNull();
        }
    }

    @Test
    @DisplayName("상세: 없는 휴게소를 조회하면 RESTAREA_NOT_FOUND 예외를 던진다")
    void detailNotFound() {
        given(restAreaRepository.findByIdWithFuelStation(9L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> restAreaService.getDetailById(9L))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode().getCode()).isEqualTo("RESTAREA_NOT_FOUND"));
    }

    private void givenDetail(FuelStation station) {
        RestArea restArea = RestArea.builder().restAreaId(1L).name("첫번째").fuelStation(station).build();
        given(restAreaRepository.findByIdWithFuelStation(1L)).willReturn(Optional.of(restArea));
    }

    private static FuelStation fuelStation(LocalDateTime updatedAt) {
        return FuelStation.builder()
                .serviceAreaCode("B00001")
                .gasolinePrice("1,779원")
                .diselPrice("1,782원")
                .lpgPrice("X")
                .updatedAt(updatedAt)
                .build();
    }

    private static Route northboundRoute(double lengthMeters, String durationMs) {
        return northboundRoute(lengthMeters, durationMs, null);
    }

    private static Route northboundRoute(double lengthMeters, String durationMs, String expresswayRanges) {
        int steps = (int) (lengthMeters / 500);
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

    private static RestArea restArea(long id, String name, String direction, Integer accessBearing, double eastMeters, double northMeters) {
        return restArea(id, name, direction, accessBearing, eastMeters, northMeters, null);
    }

    private static RestArea restArea(long id, String name, String direction, Integer accessBearing, double eastMeters, double northMeters,
                                     String roadType) {
        double[] latLng = Geo.at(eastMeters, northMeters);
        return RestArea.builder()
                .restAreaId(id)
                .roadType(roadType)
                .name(name)
                .routeDirection(direction)
                .accessBearing(accessBearing)
                .latitude(latLng[0])
                .longitude(latLng[1])
                .build();
    }
}
