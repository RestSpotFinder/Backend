package com.restspotfinder.route.geo;

import com.restspotfinder.domain.route.geo.RoutePath;
import com.restspotfinder.support.Geo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.restspotfinder.support.Geo.en;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class RoutePathTest {
    /** 기준점에서 정북으로 10km 올라가는 경로 */
    private final RoutePath northbound = Geo.path(en(0, 0), en(0, 10_000));

    @Test
    @DisplayName("경로 길이는 구간 거리의 합이다")
    void length() {
        assertThat(northbound.lengthMeters()).isCloseTo(10_000, within(20.0));
    }

    @Test
    @DisplayName("좌표가 2개 미만이면 경로를 만들 수 없다")
    void requiresTwoPoints() {
        assertThatThrownBy(() -> RoutePath.ofLatLng(new double[][]{{36.0, 127.0}}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("북쪽으로 가는 경로의 동쪽 지점은 오른쪽, 서쪽 지점은 왼쪽이다")
    void sideOfRoad() {
        double[] east = Geo.at(120, 5_000);
        double[] west = Geo.at(-120, 5_000);

        RoutePath.Pass eastPass = northbound.passesNear(east[0], east[1], 500).get(0);
        RoutePath.Pass westPass = northbound.passesNear(west[0], west[1], 500).get(0);

        assertThat(eastPass.onRightSide()).isTrue();
        assertThat(westPass.onRightSide()).isFalse();
    }

    @Test
    @DisplayName("통과 지점의 거리, 출발지 기준 진행 거리, 진행 방위각을 계산한다")
    void passMetrics() {
        double[] point = Geo.at(120, 5_000);

        List<RoutePath.Pass> passes = northbound.passesNear(point[0], point[1], 500);

        assertThat(passes).hasSize(1);
        RoutePath.Pass pass = passes.get(0);
        assertThat(pass.distanceMeters()).isCloseTo(120, within(2.0));
        assertThat(pass.offsetMeters()).isCloseTo(5_000, within(10.0));
        assertThat(RoutePath.headingDifference(pass.headingDegrees(), 0)).isLessThan(1);
    }

    @Test
    @DisplayName("반경 밖의 지점은 통과로 보지 않는다")
    void outsideRadius() {
        double[] far = Geo.at(800, 5_000);
        double[] beyondEnd = Geo.at(0, 30_000);

        assertThat(northbound.passesNear(far[0], far[1], 500)).isEmpty();
        assertThat(northbound.passesNear(beyondEnd[0], beyondEnd[1], 500)).isEmpty();
    }

    @Test
    @DisplayName("갔다가 되돌아오는 경로는 같은 지점을 두 번 통과하고, 방향과 좌우가 반대로 나온다")
    void outAndBack() {
        // 북쪽으로 10km → 동쪽으로 2km 벗어났다가 → 같은 길로 남쪽 복귀
        RoutePath roundTrip = Geo.path(en(0, 0), en(0, 10_000), en(2_000, 10_000), en(0, 10_000), en(0, 0));
        double[] point = Geo.at(120, 5_000);

        List<RoutePath.Pass> passes = roundTrip.passesNear(point[0], point[1], 500);

        assertThat(passes).hasSize(2);
        assertThat(RoutePath.headingDifference(passes.get(0).headingDegrees(), 0)).isLessThan(1);
        assertThat(passes.get(0).onRightSide()).isTrue();
        assertThat(RoutePath.headingDifference(passes.get(1).headingDegrees(), 180)).isLessThan(1);
        assertThat(passes.get(1).onRightSide()).isFalse();
        assertThat(passes.get(1).offsetMeters()).isGreaterThan(passes.get(0).offsetMeters());
    }

    @Test
    @DisplayName("방위각 차이는 0~180 사이로 계산된다")
    void headingDifference() {
        assertThat(RoutePath.headingDifference(350, 10)).isCloseTo(20, within(1e-9));
        assertThat(RoutePath.headingDifference(10, 350)).isCloseTo(20, within(1e-9));
        assertThat(RoutePath.headingDifference(90, 270)).isCloseTo(180, within(1e-9));
        assertThat(RoutePath.headingDifference(-90, 270)).isCloseTo(0, within(1e-9));
    }

    @Test
    @DisplayName("진행 거리로 경로 위 좌표를 구하고, 범위를 벗어나면 양 끝으로 고정한다")
    void pointAt() {
        double[] middle = northbound.pointAt(5_000);
        double[] expected = Geo.at(0, 5_000);

        assertThat(middle[0]).isCloseTo(expected[0], within(1e-4));
        assertThat(middle[1]).isCloseTo(expected[1], within(1e-6));
        assertThat(northbound.pointAt(-100)[0]).isCloseTo(Geo.BASE_LAT, within(1e-9));
        assertThat(northbound.pointAt(99_999)[0]).isCloseTo(Geo.at(0, 10_000)[0], within(1e-9));
    }
}
