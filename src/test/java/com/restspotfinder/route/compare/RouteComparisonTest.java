package com.restspotfinder.route.compare;

import com.restspotfinder.domain.route.geo.RoutePath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class RouteComparisonTest {

    @Test
    @DisplayName("같은 경로는 100% 겹친다")
    void identical() {
        RoutePath path = straight(36.0, 127.0, 36.0, 127.1);

        assertThat(RouteComparison.overlapRatio(path, path)).isEqualTo(1.0);
    }

    @Test
    @DisplayName("1km 떨어져 나란히 가는 경로는 겹치지 않는다")
    void parallel() {
        RoutePath north = straight(36.009, 127.0, 36.009, 127.1);
        RoutePath south = straight(36.0, 127.0, 36.0, 127.1);

        assertThat(RouteComparison.overlapRatio(north, south)).isZero();
    }

    @Test
    @DisplayName("앞 절반만 같은 길이면 겹침 비율은 절반쯤이다")
    void halfShared() {
        // 동쪽으로 10km 가는 기준 경로와, 5km 같이 가다가 북쪽으로 꺾어 5km 가는 경로
        RoutePath base = straight(36.0, 127.0, 36.0, 127.111);
        RoutePath other = RoutePath.ofLatLng(new double[][]{{36.0, 127.0}, {36.0, 127.0555}, {36.045, 127.0555}});

        assertThat(RouteComparison.overlapRatio(base, other)).isCloseTo(0.5, within(0.05));
    }

    @Test
    @DisplayName("휴게소 목록을 공통, 네이버에만, 카카오에만으로 나눈다")
    void restAreaDiff() {
        RouteComparison.RestAreaDiff diff = RouteComparison.restAreaDiff(
                List.of("죽전(부산)", "망향(부산)", "칠곡(부산)"),
                List.of("죽전(부산)", "칠곡(부산)", "건천(부산)"));

        assertThat(diff.common()).containsExactly("죽전(부산)", "칠곡(부산)");
        assertThat(diff.onlyNaver()).containsExactly("망향(부산)");
        assertThat(diff.onlyKakao()).containsExactly("건천(부산)");
        assertThat(diff.same()).isFalse();
        assertThat(RouteComparison.restAreaDiff(List.of("a"), List.of("a")).same()).isTrue();
    }

    private static RoutePath straight(double fromLat, double fromLng, double toLat, double toLng) {
        return RoutePath.ofLatLng(new double[][]{{fromLat, fromLng}, {toLat, toLng}});
    }
}
