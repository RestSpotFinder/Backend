package com.restspotfinder.sleeparea;

import com.restspotfinder.domain.route.geo.ExpresswayRanges;
import com.restspotfinder.domain.route.geo.RoutePath;
import com.restspotfinder.domain.sleeparea.domain.SleepArea;
import com.restspotfinder.domain.sleeparea.locator.SleepAreaLocator;
import com.restspotfinder.domain.sleeparea.locator.SleepAreaOnRoute;
import com.restspotfinder.support.Geo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.restspotfinder.support.Geo.en;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SleepAreaLocatorTest {
    /** 기준점에서 정북으로 20km 올라가는 경로 */
    private final RoutePath northbound = Geo.path(en(0, 0), en(0, 20_000));
    private final SleepAreaLocator locator = new SleepAreaLocator();

    @Test
    @DisplayName("진행 방향과 진입 방위각이 맞는 졸음쉼터만 찾는다")
    void matchesHeading() {
        SleepArea northSide = sleepArea("북행", 0, true, 30, 5_000);
        SleepArea southSide = sleepArea("남행", 180, true, -30, 5_000);

        List<SleepAreaOnRoute> found = locator.locate(northbound, List.of(northSide, southSide));

        assertThat(found).extracting(located -> located.sleepArea().getSleepAreaName()).containsExactly("북행");
        assertThat(found.get(0).offsetMeters()).isCloseTo(5_000, within(30.0));
    }

    @Test
    @DisplayName("좌표가 반대편 차로 쪽에 찍혀 있어도 진입 방위각이 맞으면 찾는다")
    void bearingWinsOverSide() {
        SleepArea pinnedOnLeft = sleepArea("좌표 오차", 0, true, -20, 5_000);

        assertThat(locator.locate(northbound, List.of(pinnedOnLeft))).hasSize(1);
    }

    @Test
    @DisplayName("방향이 확인되지 않았거나 진입 방위각이 없는 곳은 제외한다")
    void excludesUnconfirmed() {
        SleepArea unconfirmed = sleepArea("보류", 0, false, 30, 5_000);
        SleepArea noBearing = sleepArea("방위각 없음", null, true, 30, 8_000);

        assertThat(locator.locate(northbound, List.of(unconfirmed, noBearing))).isEmpty();
    }

    @Test
    @DisplayName("경로에서 300m 넘게 떨어진 곳은 제외한다")
    void excludesFarAway() {
        SleepArea near = sleepArea("가까움", 0, true, 290, 5_000);
        SleepArea far = sleepArea("멂", 0, true, 320, 8_000);

        assertThat(locator.locate(northbound, List.of(near, far)))
                .extracting(located -> located.sleepArea().getSleepAreaName())
                .containsExactly("가까움");
    }

    @Test
    @DisplayName("경로 진행 순서대로 정렬한다")
    void sortedAlongRoute() {
        List<SleepAreaOnRoute> found = locator.locate(northbound, List.of(
                sleepArea("셋째", 0, true, 30, 15_000),
                sleepArea("첫째", 0, true, 30, 2_000),
                sleepArea("둘째", 0, true, 30, 9_000)));

        assertThat(found).extracting(located -> located.sleepArea().getSleepAreaName())
                .containsExactly("첫째", "둘째", "셋째");
    }

    @Test
    @DisplayName("고속국도 졸음쉼터는 국도를 달리는 구간에서 빼고, 도로종류가 없는 곳은 남긴다")
    void excludesExpresswayShelterWhileOnGeneralRoad() {
        // 5km ~ 15km 가 고속도로
        ExpresswayRanges.Spans expressways = ExpresswayRanges.decode("50-150").toSpans(northbound);
        SleepArea onExpressway = withRouteType(sleepArea("고속(중간)", 0, true, 30, 10_000), SleepArea.EXPRESSWAY_ROUTE_TYPE);
        SleepArea besideGeneralRoad = withRouteType(sleepArea("고속(옆)", 0, true, 30, 18_000), SleepArea.EXPRESSWAY_ROUTE_TYPE);
        SleepArea unclassified = withRouteType(sleepArea("미분류", 0, true, 30, 18_500), "미분류");

        List<SleepAreaOnRoute> found = locator.locate(northbound, expressways, List.of(onExpressway, besideGeneralRoad, unclassified));

        assertThat(found).extracting(located -> located.sleepArea().getSleepAreaName()).containsExactly("고속(중간)", "미분류");
        assertThat(locator.locate(northbound, List.of(besideGeneralRoad))).hasSize(1);
    }

    private static SleepArea withRouteType(SleepArea sleepArea, String routeType) {
        return SleepArea.builder()
                .sleepAreaName(sleepArea.getSleepAreaName())
                .accessBearing(sleepArea.getAccessBearing())
                .directionConfirmed(sleepArea.isDirectionConfirmed())
                .latitude(sleepArea.getLatitude())
                .longitude(sleepArea.getLongitude())
                .routeType(routeType)
                .build();
    }

    private static SleepArea sleepArea(String name, Integer accessBearing, boolean confirmed, double eastMeters, double northMeters) {
        double[] latLng = Geo.at(eastMeters, northMeters);
        return SleepArea.builder()
                .sleepAreaName(name)
                .accessBearing(accessBearing)
                .directionConfirmed(confirmed)
                .latitude(latLng[0])
                .longitude(latLng[1])
                .build();
    }
}
