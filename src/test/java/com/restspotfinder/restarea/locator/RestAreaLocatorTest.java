package com.restspotfinder.restarea.locator;

import com.restspotfinder.domain.restarea.entity.RestArea;
import com.restspotfinder.domain.restarea.locator.RestAreaLocator;
import com.restspotfinder.domain.restarea.locator.RestAreaOnRoute;
import com.restspotfinder.domain.route.geo.RoutePath;
import com.restspotfinder.support.Geo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.restspotfinder.support.Geo.en;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class RestAreaLocatorTest {
    private static final int NORTH = 0;
    private static final int EAST = 90;
    private static final int SOUTH = 180;

    private final RestAreaLocator locator = new RestAreaLocator();
    /** 기준점에서 정북으로 20km 올라가는 경로 */
    private final RoutePath northbound = Geo.path(en(0, 0), en(0, 20_000));

    @Test
    @DisplayName("마주 보는 상·하행 휴게소 중 진행 방향과 진입 방위각이 맞는 쪽만 찾는다")
    void picksMatchingDirection() {
        RestArea up = restArea("죽전(서울)", "상행", NORTH, 120, 5_000);
        RestArea down = restArea("죽전(부산)", "하행", SOUTH, -120, 5_000);

        List<RestAreaOnRoute> found = locator.locate(northbound, List.of(up, down));

        assertThat(names(found)).containsExactly("죽전(서울)");
    }

    @Test
    @DisplayName("좌표를 공유하는 통합 휴게소는 방향에 맞는 항목 하나만 찾는다")
    void sharedCoordinatePair() {
        RestArea toGangneung = restArea("덕평(강릉)", "하행", NORTH, 150, 5_000);
        RestArea toIncheon = restArea("덕평(인천)", "상행", SOUTH, 150, 5_000);

        List<RestAreaOnRoute> found = locator.locate(northbound, List.of(toGangneung, toIncheon));

        assertThat(names(found)).containsExactly("덕평(강릉)");
    }

    @Test
    @DisplayName("좌표가 반대편에 찍혀 있어도 진입 방위각이 맞으면 찾는다")
    void bearingWinsOverSide() {
        RestArea wrongSideCoordinate = restArea("함안(부산)", "하행", NORTH, -180, 5_000);

        List<RestAreaOnRoute> found = locator.locate(northbound, List.of(wrongSideCoordinate));

        assertThat(names(found)).containsExactly("함안(부산)");
    }

    @Test
    @DisplayName("양방향 휴게소는 어느 쪽에 있든 찾는다")
    void bothDirections() {
        RestArea left = restArea("옥천만남의광장", RestArea.BOTH_DIRECTIONS, null, -100, 5_000);

        assertThat(names(locator.locate(northbound, List.of(left)))).containsExactly("옥천만남의광장");
    }

    @Test
    @DisplayName("진입 방위각이 없는 단방향 휴게소는 진행 방향 오른쪽에 있을 때만 찾는다")
    void fallsBackToRightSide() {
        RestArea right = restArea("신규(오른쪽)", "상행", null, 120, 5_000);
        RestArea left = restArea("신규(왼쪽)", "하행", null, -120, 5_000);

        List<RestAreaOnRoute> found = locator.locate(northbound, List.of(right, left));

        assertThat(names(found)).containsExactly("신규(오른쪽)");
    }

    @Test
    @DisplayName("분기점에서 교차하는 다른 노선의 휴게소는 방위각이 달라 제외된다")
    void excludesCrossingHighway() {
        // 동서로 지나가는 노선의 휴게소가 경로 300m 옆에 있는 상황
        RestArea eastbound = restArea("교차노선(동쪽행)", "하행", EAST, 300, 5_000);
        RestArea westbound = restArea("교차노선(서쪽행)", "상행", 270, 300, 5_050);

        assertThat(locator.locate(northbound, List.of(eastbound, westbound))).isEmpty();
    }

    @Test
    @DisplayName("경로에서 500m 넘게 떨어진 휴게소는 제외된다")
    void excludesFarAway() {
        RestArea far = restArea("먼휴게소", "상행", NORTH, 650, 5_000);

        assertThat(locator.locate(northbound, List.of(far))).isEmpty();
    }

    @Test
    @DisplayName("직선거리가 아니라 경로 진행 순서대로 정렬한다")
    void ordersAlongRoute() {
        // 북쪽으로 20km 갔다가 2km 옆 도로로 되돌아오는 U자 경로.
        // B 는 출발지에서 직선으로는 가깝지만 경로상으로는 맨 마지막이다.
        RoutePath uShaped = Geo.path(en(0, 0), en(0, 20_000), en(2_000, 20_000), en(2_000, 0));
        RestArea a = restArea("A", "상행", NORTH, 120, 15_000);
        RestArea b = restArea("B", "하행", SOUTH, 1_880, 1_000);
        RestArea c = restArea("C", "하행", SOUTH, 1_880, 10_000);

        List<RestAreaOnRoute> found = locator.locate(uShaped, List.of(b, c, a));

        assertThat(names(found)).containsExactly("A", "C", "B");
        assertThat(found.get(0).offsetMeters()).isCloseTo(15_000, within(30.0));
        assertThat(found.get(1).offsetMeters()).isCloseTo(20_000 + 2_000 + 10_000, within(60.0));
    }

    @Test
    @DisplayName("같은 길로 왕복하는 경로는 갈 때와 올 때의 휴게소를 모두 찾는다")
    void roundTripFindsBoth() {
        RoutePath roundTrip = Geo.path(en(0, 0), en(0, 20_000), en(1_000, 20_000), en(0, 20_000), en(0, 0));
        RestArea up = restArea("죽전(서울)", "상행", NORTH, 120, 5_000);
        RestArea down = restArea("죽전(부산)", "하행", SOUTH, -120, 5_000);

        List<RestAreaOnRoute> found = locator.locate(roundTrip, List.of(down, up));

        assertThat(names(found)).containsExactly("죽전(서울)", "죽전(부산)");
    }

    @Test
    @DisplayName("진입 방위각 허용 오차는 60도다")
    void headingTolerance() {
        RestArea within = restArea("허용", "상행", 55, 120, 5_000);
        RestArea outside = restArea("초과", "상행", 65, 120, 6_000);

        assertThat(names(locator.locate(northbound, List.of(within, outside)))).containsExactly("허용");
    }

    private static RestArea restArea(String name, String direction, Integer accessBearing, double eastMeters, double northMeters) {
        double[] latLng = Geo.at(eastMeters, northMeters);
        return RestArea.builder()
                .name(name)
                .routeDirection(direction)
                .accessBearing(accessBearing)
                .latitude(latLng[0])
                .longitude(latLng[1])
                .build();
    }

    private static List<String> names(List<RestAreaOnRoute> found) {
        return found.stream().map(located -> located.restArea().getName()).toList();
    }
}
