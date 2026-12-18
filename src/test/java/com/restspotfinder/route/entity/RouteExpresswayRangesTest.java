package com.restspotfinder.route.entity;

import com.restspotfinder.domain.route.controller.request.RouteRequestDTO;
import com.restspotfinder.domain.route.entity.NaverRoute;
import com.restspotfinder.domain.route.entity.Route;
import com.restspotfinder.domain.route.enums.RouteOption;
import com.restspotfinder.domain.route.geo.ExpresswayRanges;
import com.restspotfinder.domain.route.geo.RoutePath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;

import static org.assertj.core.api.Assertions.assertThat;

class RouteExpresswayRangesTest {

    @Test
    @DisplayName("네이버 경로의 고속도로 구간을 문자열로 저장하고, 저장한 경로에서 거리 구간으로 되살린다")
    void storesAndRestores() {
        Route route = Route.from(naverRoute(ExpresswayRanges.decode("2-8")), 1L, request());

        assertThat(route.getExpresswayRanges()).isEqualTo("2-8");

        RoutePath path = RoutePath.from(route.getLineString());
        ExpresswayRanges.Spans spans = route.getExpresswaySpans(path);
        // 꼭짓점이 약 1.1km 간격(위도 0.01°): 2~8번 꼭짓점 = 약 2.2~8.9km
        assertThat(spans.clearlyOnExpressway(path.offsetAtIndex(5))).isTrue();
        assertThat(spans.clearlyOffExpressway(path.offsetAtIndex(0))).isTrue();
        assertThat(spans.clearlyOffExpressway(path.offsetAtIndex(10))).isTrue();
    }

    @Test
    @DisplayName("고속도로 구간을 모르는 경로는 null 로 저장하고 아무것도 거르지 않는다")
    void unknownIsNull() {
        Route route = Route.from(naverRoute(ExpresswayRanges.unknown()), 1L, request());

        assertThat(route.getExpresswayRanges()).isNull();
        RoutePath path = RoutePath.from(route.getLineString());
        assertThat(route.getExpresswaySpans(path).clearlyOnExpressway(path.lengthMeters() / 2)).isFalse();
        assertThat(route.getExpresswaySpans(path).clearlyOffExpressway(path.lengthMeters() / 2)).isFalse();
    }

    @Test
    @DisplayName("고속도로를 타지 않는 경로는 빈 문자열로 저장한다")
    void noExpresswayIsEmpty() {
        Route route = Route.from(naverRoute(ExpresswayRanges.fromGuides(java.util.List.of(), 10)), 1L, request());

        assertThat(route.getExpresswayRanges()).isEmpty();
        RoutePath path = RoutePath.from(route.getLineString());
        assertThat(route.getExpresswaySpans(path).clearlyOffExpressway(path.lengthMeters() / 2)).isTrue();
    }

    private static NaverRoute naverRoute(ExpresswayRanges ranges) {
        Coordinate[] path = new Coordinate[11];
        for (int i = 0; i <= 10; i++) {
            path[i] = new Coordinate(127.0, 36.0 + i * 0.01);
        }
        return NaverRoute.builder()
                .option(RouteOption.optimal)
                .distance("11100")
                .duration("600000")
                .path(path)
                .expresswayRanges(ranges)
                .build();
    }

    private static RouteRequestDTO request() {
        RouteRequestDTO request = new RouteRequestDTO();
        request.setStart("127.0,36.0");
        request.setGoal("127.0,36.1");
        return request;
    }
}
