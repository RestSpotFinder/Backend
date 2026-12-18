package com.restspotfinder.restarea.locator;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.restspotfinder.domain.restarea.entity.RestArea;
import com.restspotfinder.domain.restarea.locator.RestAreaLocator;
import com.restspotfinder.domain.restarea.locator.RestAreaOnRoute;
import com.restspotfinder.domain.route.geo.PolylineCodec;
import com.restspotfinder.domain.route.geo.RoutePath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.locationtech.jts.geom.GeometryFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 실제 휴게소 데이터(236곳)와 실제 네이버 경로로 검증하는 회귀 테스트.
 * <p>
 * fixtures/routes.json 의 경로는 시청 → 시청 처럼 공공 지점 사이의 검색 결과이고,
 * 기대값은 기존 로직(IC weight 방식)의 결과와 대조해 확인했다.
 * 유일한 차이는 "대구 → 광주" 경로로, 기존 로직은 반대 방향인 (대구) 휴게소를 돌려주고 있었다.
 */
class RestAreaLocatorGoldenTest {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static List<RestArea> restAreas;
    private static JsonNode routes;

    private final RestAreaLocator locator = new RestAreaLocator();

    @BeforeAll
    static void loadFixtures() throws IOException {
        restAreas = new ArrayList<>();
        for (JsonNode node : readJson("/fixtures/rest-areas.json")) {
            restAreas.add(RestArea.builder()
                    .restAreaId(node.get("restAreaId").asLong())
                    .name(node.get("name").asString())
                    .routeName(node.get("routeName").asString())
                    .routeDirection(node.get("routeDirection").asString())
                    .latitude(node.get("latitude").asDouble())
                    .longitude(node.get("longitude").asDouble())
                    .accessBearing(node.get("accessBearing").isNull() ? null : node.get("accessBearing").asInt())
                    .build());
        }
        routes = readJson("/fixtures/routes.json");
    }

    @TestFactory
    @DisplayName("실제 경로에서 진입 가능한 휴게소를 경로 순서대로 찾는다")
    List<DynamicTest> realRoutes() {
        return StreamSupport.stream(routes.spliterator(), false)
                .map(route -> DynamicTest.dynamicTest(route.get("name").asString(), () -> {
                    List<String> expected = StreamSupport.stream(route.get("expectedRestAreas").spliterator(), false)
                            .map(JsonNode::asString)
                            .toList();

                    List<RestAreaOnRoute> found = locator.locate(pathOf(route), restAreas);

                    assertThat(found.stream().map(located -> located.restArea().getName()).toList())
                            .containsExactlyElementsOf(expected);
                }))
                .toList();
    }

    @Test
    @DisplayName("대구 → 광주 경로는 광주 방향 휴게소만 돌려준다 (기존 로직은 대구 방향을 돌려줬다)")
    void daeguToGwangju() {
        JsonNode route = StreamSupport.stream(routes.spliterator(), false)
                .filter(node -> node.get("name").asString().startsWith("대구광역시청"))
                .findFirst()
                .orElseThrow();

        List<RestAreaOnRoute> found = locator.locate(pathOf(route), restAreas);

        assertThat(found).isNotEmpty();
        assertThat(found).allSatisfy(located -> assertThat(located.restArea().getName()).endsWith("(광주)"));
    }

    @Test
    @DisplayName("밀양울산선 울주 휴게소는 동쪽으로 가면 (울산), 서쪽으로 가면 (함양) 하나만 찾는다")
    void ulju() {
        // 두 휴게소 사이(위도 35.512)를 동서로 지나는 6km 직선
        RoutePath eastbound = straight(35.512, 129.10, 35.512, 129.16);
        RoutePath westbound = straight(35.512, 129.16, 35.512, 129.10);

        assertThat(namesOf(locator.locate(eastbound, restAreas))).containsExactly("울주(울산)");
        assertThat(namesOf(locator.locate(westbound, restAreas))).containsExactly("울주(함양)");
    }

    @Test
    @DisplayName("울주 휴게소는 오른쪽 규칙이 아니라 진입 방위각으로 판정한다")
    void uljuUsesBearing() {
        assertThat(restAreas.stream()
                .filter(restArea -> restArea.getName().startsWith("울주"))
                .map(RestArea::getAccessBearing))
                .hasSize(2)
                .doesNotContainNull();
    }

    @Test
    @DisplayName("찾은 휴게소는 출발지 기준 거리가 늘어나는 순서이고 경로 길이를 넘지 않는다")
    void offsetsAreMonotonic() {
        for (JsonNode route : routes) {
            RoutePath path = pathOf(route);
            List<RestAreaOnRoute> found = locator.locate(path, restAreas);

            assertThat(found).isSortedAccordingTo((a, b) -> Double.compare(a.offsetMeters(), b.offsetMeters()));
            assertThat(found).allSatisfy(located -> {
                assertThat(located.offsetMeters()).isBetween(0.0, path.lengthMeters());
                assertThat(located.distanceFromRouteMeters()).isLessThanOrEqualTo(RestAreaLocator.SEARCH_RADIUS_METERS);
            });
        }
    }

    private static RoutePath straight(double fromLat, double fromLng, double toLat, double toLng) {
        return RoutePath.ofLatLng(new double[][]{{fromLat, fromLng}, {toLat, toLng}});
    }

    private static List<String> namesOf(List<RestAreaOnRoute> found) {
        return found.stream().map(located -> located.restArea().getName()).toList();
    }

    private static RoutePath pathOf(JsonNode route) {
        return RoutePath.from(new GeometryFactory().createLineString(PolylineCodec.decode(route.get("polyline").asString())));
    }

    private static JsonNode readJson(String resource) throws IOException {
        try (InputStream inputStream = RestAreaLocatorGoldenTest.class.getResourceAsStream(resource)) {
            return OBJECT_MAPPER.readTree(inputStream);
        }
    }
}
