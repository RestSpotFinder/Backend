package com.restspotfinder.alldata;

import com.restspotfinder.domain.restarea.entity.RestArea;
import com.restspotfinder.domain.restarea.locator.RestAreaLocator;
import com.restspotfinder.domain.route.geo.ExpresswayRanges;
import com.restspotfinder.domain.route.geo.RoutePath;
import com.restspotfinder.domain.sleeparea.domain.SleepArea;
import com.restspotfinder.domain.sleeparea.locator.SleepAreaLocator;
import com.restspotfinder.support.AreaFixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.util.List;
import java.util.stream.Stream;

import static com.restspotfinder.support.AreaFixtures.label;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 휴게소 776곳·졸음쉼터 372곳 하나하나에 대해, 그곳 옆을 곧게 지나가는 가상 도로를 만들어 판정을 확인한다.
 * <p>
 * 도로는 대상의 진입 방위각(없으면 정북) 방향으로 달리고, 대상은 진행 방향 오른쪽 80m 에 있다.
 * 같은 도로를 반대로 달리는 경우와, 그 도로가 고속도로 / 일반도로인 경우를 모두 본다 (곳마다 4가지).
 * <ul>
 *     <li>방향: 양방향은 둘 다, 단방향은 진입 방향으로 달릴 때만</li>
 *     <li>도로 종류: 고속도로 휴게소는 고속도로에서만, 일반도로 휴게소는 일반도로에서만</li>
 *     <li>고속도로 구간 정보가 없는 경로(옛 경로)에서는 방향만 본다</li>
 * </ul>
 */
class EveryAreaDriveByTest {
    private static final double SIDE_METERS = 80;

    private final RestAreaLocator restAreaLocator = new RestAreaLocator();
    private final SleepAreaLocator sleepAreaLocator = new SleepAreaLocator();

    private static double headingOf(Integer accessBearing) {
        return accessBearing == null ? 0 : accessBearing;
    }

    /** 경로 전체가 고속도로인 경우 / 고속도로가 없는 경우 / 정보가 없는 경우 */
    private static ExpresswayRanges.Spans spans(RoutePath path, Road road) {
        return switch (road) {
            case EXPRESSWAY -> ExpresswayRanges.decode("0-" + (path.size() - 1)).toSpans(path);
            case GENERAL -> ExpresswayRanges.decode("").toSpans(path);
            case UNKNOWN -> ExpresswayRanges.Spans.UNKNOWN;
        };
    }

    @TestFactory
    @DisplayName("휴게소 776곳: 진입 방향·반대 방향 × 고속도로·일반도로·정보 없음")
    Stream<DynamicTest> everyRestArea() {
        return AreaFixtures.restAreas().stream().map(restArea -> DynamicTest.dynamicTest(label(restArea), () -> {
            double heading = headingOf(restArea.getAccessBearing());
            RoutePath forward = AreaFixtures.straightRoadPassing(restArea.getLatitude(), restArea.getLongitude(), heading, SIDE_METERS);
            RoutePath reverse = AreaFixtures.sameRoadReversed(restArea.getLatitude(), restArea.getLongitude(), heading, SIDE_METERS);
            boolean bothDirections = RestArea.BOTH_DIRECTIONS.equals(restArea.getRouteDirection());

            for (Road road : Road.values()) {
                boolean roadFits = road.fits(restArea.getRoadType());
                assertThat(found(forward, road, restArea))
                        .as("%s 진입 방향, %s", label(restArea), road.label)
                        .isEqualTo(roadFits);
                assertThat(found(reverse, road, restArea))
                        .as("%s 반대 방향, %s", label(restArea), road.label)
                        .isEqualTo(roadFits && bothDirections);
            }
        }));
    }

    @TestFactory
    @DisplayName("졸음쉼터 372곳: 확인된 곳만, 진입 방향으로, 고속국도는 고속도로에서만")
    Stream<DynamicTest> everySleepArea() {
        return AreaFixtures.sleepAreas().stream().map(sleepArea -> DynamicTest.dynamicTest(label(sleepArea), () -> {
            double heading = headingOf(sleepArea.getAccessBearing());
            RoutePath forward = AreaFixtures.straightRoadPassing(sleepArea.getLatitude(), sleepArea.getLongitude(), heading, SIDE_METERS);
            RoutePath reverse = AreaFixtures.sameRoadReversed(sleepArea.getLatitude(), sleepArea.getLongitude(), heading, SIDE_METERS);
            boolean shown = sleepArea.isDirectionConfirmed() && sleepArea.getAccessBearing() != null;
            boolean expresswayOnly = SleepArea.EXPRESSWAY_ROUTE_TYPE.equals(sleepArea.getRouteType());

            for (Road road : Road.values()) {
                boolean roadFits = !expresswayOnly || road != Road.GENERAL;
                assertThat(found(forward, road, sleepArea))
                        .as("%s 진입 방향, %s", label(sleepArea), road.label)
                        .isEqualTo(shown && roadFits);
                assertThat(found(reverse, road, sleepArea))
                        .as("%s 반대 방향, %s", label(sleepArea), road.label)
                        .isFalse();
            }
        }));
    }

    private boolean found(RoutePath path, Road road, RestArea restArea) {
        return !restAreaLocator.locate(path, spans(path, road), List.of(restArea)).isEmpty();
    }

    private boolean found(RoutePath path, Road road, SleepArea sleepArea) {
        return !sleepAreaLocator.locate(path, spans(path, road), List.of(sleepArea)).isEmpty();
    }

    private enum Road {
        EXPRESSWAY("고속도로 경로"),
        GENERAL("일반도로 경로"),
        UNKNOWN("도로 정보 없는 경로");

        private final String label;

        Road(String label) {
            this.label = label;
        }

        /** 이 도로를 달릴 때 해당 도로 종류의 휴게소에 들어갈 수 있는지 */
        boolean fits(String roadType) {
            return switch (this) {
                case EXPRESSWAY -> !RestArea.ROAD_TYPE_GENERAL.equals(roadType);
                case GENERAL -> !RestArea.ROAD_TYPE_EXPRESSWAY.equals(roadType);
                case UNKNOWN -> true;
            };
        }
    }
}
