package com.restspotfinder.sleeparea;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.restspotfinder.domain.restarea.entity.RestArea;
import com.restspotfinder.domain.route.geo.PolylineCodec;
import com.restspotfinder.domain.route.geo.RoutePath;
import com.restspotfinder.domain.sleeparea.domain.SleepArea;
import com.restspotfinder.domain.sleeparea.locator.SleepAreaLocator;
import com.restspotfinder.domain.sleeparea.locator.SleepAreaOnRoute;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 실제 졸음쉼터 데이터(231곳)와 실제 네이버 경로로 검증한다.
 * 졸음쉼터는 기대 목록을 대조할 기존 구현이 없으므로, 어떤 경로에서도 지켜져야 하는 성질을 확인한다.
 */
class SleepAreaRealRouteTest {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static List<SleepArea> sleepAreas;
    private static JsonNode routes;
    private final SleepAreaLocator locator = new SleepAreaLocator();

    @BeforeAll
    static void loadFixtures() throws IOException {
        sleepAreas = new ArrayList<>();
        long id = 1;
        for (JsonNode node : readJson("/fixtures/sleep-areas.json")) {
            sleepAreas.add(SleepArea.builder()
                    .sleepAreaId(id++)
                    .sleepAreaName(node.get("name").asText())
                    .routeName(node.get("routeName").asText())
                    .routeDirection(node.get("routeDirection").asText())
                    .latitude(node.get("latitude").asDouble())
                    .longitude(node.get("longitude").asDouble())
                    .accessBearing(node.get("accessBearing").isNull() ? null : node.get("accessBearing").asInt())
                    .directionConfirmed(node.get("directionConfirmed").asBoolean())
                    .build());
        }
        routes = readJson("/fixtures/routes.json");
    }

    @Test
    @DisplayName("231곳 중 방향이 확인된 188곳만 조회 대상이다")
    void confirmedCount() {
        assertThat(sleepAreas).hasSize(231);
        assertThat(sleepAreas.stream().filter(SleepArea::isDirectionConfirmed)).hasSize(188);
    }

    @Test
    @DisplayName("서울 → 부산 경로에서 졸음쉼터를 찾고, 진행 순서대로 정렬되어 있다")
    void seoulToBusan() {
        RoutePath path = pathOf(route("서울특별시청 → 부산광역시청"));

        List<SleepAreaOnRoute> found = locator.locate(path, sleepAreas);

        assertThat(found).hasSizeGreaterThanOrEqualTo(5);
        assertThat(found).isSortedAccordingTo((a, b) -> Double.compare(a.offsetMeters(), b.offsetMeters()));
        assertThat(found).allSatisfy(located -> {
            assertThat(located.offsetMeters()).isBetween(0.0, path.lengthMeters());
            assertThat(located.sleepArea().isDirectionConfirmed()).isTrue();
        });
    }

    @Test
    @DisplayName("찾은 졸음쉼터는 모두 경로 진행 방향과 진입 방위각이 60도 이내로 맞는다")
    void headingMatches() {
        for (JsonNode route : routes) {
            RoutePath path = pathOf(route);

            assertThat(locator.locate(path, sleepAreas)).allSatisfy(located -> {
                double heading = path.headingAt(located.offsetMeters());
                assertThat(RoutePath.headingDifference(heading, located.sleepArea().getAccessBearing()))
                        .as(located.sleepArea().getSleepAreaName())
                        .isLessThanOrEqualTo(RestArea.MAX_HEADING_DIFFERENCE);
            });
        }
    }

    @Test
    @DisplayName("같은 길을 반대로 달리면 겹치는 졸음쉼터가 하나도 없다")
    void reverseRouteSharesNothing() {
        for (JsonNode route : routes) {
            Coordinate[] forward = PolylineCodec.decode(route.get("polyline").asText());
            Coordinate[] backward = new Coordinate[forward.length];
            for (int i = 0; i < forward.length; i++) {
                backward[i] = forward[forward.length - 1 - i];
            }

            Set<Long> onForward = idsOn(forward);
            Set<Long> onBackward = idsOn(backward);

            assertThat(onForward).as(route.get("name").asText()).doesNotContainAnyElementsOf(onBackward);
        }
    }

    private Set<Long> idsOn(Coordinate[] coordinates) {
        RoutePath path = RoutePath.from(new GeometryFactory().createLineString(coordinates));
        return locator.locate(path, sleepAreas).stream()
                .map(located -> located.sleepArea().getSleepAreaId())
                .collect(Collectors.toSet());
    }

    private static JsonNode route(String name) {
        for (JsonNode route : routes) {
            if (route.get("name").asText().equals(name)) {
                return route;
            }
        }
        throw new IllegalArgumentException(name);
    }

    private static RoutePath pathOf(JsonNode route) {
        return RoutePath.from(new GeometryFactory().createLineString(PolylineCodec.decode(route.get("polyline").asText())));
    }

    private static JsonNode readJson(String resource) throws IOException {
        try (InputStream in = SleepAreaRealRouteTest.class.getResourceAsStream(resource)) {
            return OBJECT_MAPPER.readTree(in);
        }
    }
}
