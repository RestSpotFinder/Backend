package com.restspotfinder.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.restspotfinder.domain.restarea.entity.RestArea;
import com.restspotfinder.domain.restarea.repository.RestAreaRepository;
import com.restspotfinder.domain.route.entity.NaverRoute;
import com.restspotfinder.domain.route.enums.RouteOption;
import com.restspotfinder.domain.route.geo.PolylineCodec;
import com.restspotfinder.domain.route.repository.RouteRepository;
import com.restspotfinder.domain.route.service.NaverRouteService;
import com.restspotfinder.domain.search.entity.Search;
import com.restspotfinder.domain.search.enums.SearchType;
import com.restspotfinder.domain.search.repository.SearchRepository;
import com.restspotfinder.domain.sleeparea.domain.SleepArea;
import com.restspotfinder.domain.sleeparea.repository.SleepAreaRepository;
import com.restspotfinder.support.Geo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.GZIPInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 애플리케이션 전체를 띄워 HTTP 로 호출하는 테스트.
 * 네이버 API 만 가짜로 바꾸고, DB 는 실제 PostGIS 컨테이너를 쓴다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
class ApiIntegrationTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGIS = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:17-3.5").asCompatibleSubstituteFor("postgres"));

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String START = "127.0,36.0";
    /** 기준점에서 정북으로 60km 올라가는 경로 (좌표 601개) */
    private static final Coordinate[] PATH = northboundPath(60_000, 100);

    @LocalServerPort
    private int port;
    @Autowired
    private RestAreaRepository restAreaRepository;
    @Autowired
    private RouteRepository routeRepository;
    @Autowired
    private SearchRepository searchRepository;
    @Autowired
    private SleepAreaRepository sleepAreaRepository;
    @MockitoBean
    private NaverRouteService naverRouteService;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeEach
    void setUp() {
        routeRepository.deleteAll();
        searchRepository.deleteAll();
        restAreaRepository.deleteAll();
        sleepAreaRepository.deleteAll();
        restAreaRepository.saveAll(List.of(
                restArea("둘째(상행)", "상행", 0, 120, 45_000),
                restArea("첫째(상행)", "상행", 0, 120, 15_000),
                restArea("첫째(하행)", "하행", 180, -120, 15_000)));
        given(naverRouteService.getRouteData(any())).willReturn(List.of(NaverRoute.builder()
                .option(RouteOption.optimal)
                .distance("60000")
                .duration("3600000")
                .tollFare("0")
                .fuelPrice("7000")
                .path(PATH)
                .build()));
    }

    @Test
    @DisplayName("경로를 검색하고, 그 경로의 휴게소를 진행 순서대로 조회한다")
    void searchRouteThenRestAreas() throws Exception {
        JsonNode routes = getJson("/api/route?start=" + START + "&goal=127.0,36.54&startName=출발&goalName=도착");

        assertThat(routes).hasSize(1);
        JsonNode route = routes.get(0);
        assertThat(route.get("coordinates")).hasSize(PATH.length);
        assertThat(route.get("optionText").asText()).isEqualTo("실시간 최적");

        JsonNode restAreas = getJson("/api/restarea/route?routeId=" + route.get("routeId").asLong());

        assertThat(restAreas).extracting(node -> node.get("name").asText()).containsExactly("첫째(상행)", "둘째(상행)");
        assertThat(restAreas.get(0).get("distanceFromStart").asDouble()).isBetween(14.8, 15.2);
        assertThat(restAreas.get(0).get("nextRestAreaDistance").asInt()).isEqualTo(30);
        assertThat(restAreas.get(0).get("minutesFromStart").asInt()).isEqualTo(15);
        assertThat(restAreas.get(1).get("nextRestAreaDistance").asInt()).isZero();
    }

    @Test
    @DisplayName("경로의 졸음쉼터를 진행 순서대로 조회하고, 방향이 확인되지 않은 곳은 빠진다")
    void sleepAreasOnRoute() throws Exception {
        sleepAreaRepository.saveAll(List.of(
                sleepArea("둘째", 0, true, 30, 40_000),
                sleepArea("첫째", 0, true, 30, 10_000),
                sleepArea("반대 방향", 180, true, -30, 20_000),
                sleepArea("보류", 0, false, 30, 30_000)));
        long routeId = getJson("/api/route?start=" + START + "&goal=127.0,36.54").get(0).get("routeId").asLong();

        JsonNode sleepAreas = getJson("/api/sleeparea/route?routeId=" + routeId);

        assertThat(sleepAreas).extracting(node -> node.get("name").asText()).containsExactly("첫째", "둘째");
        assertThat(sleepAreas.get(0).get("distanceFromStart").asDouble()).isBetween(9.8, 10.2);
        assertThat(sleepAreas.get(0).get("minutesFromStart").asInt()).isEqualTo(10);
        assertThat(sleepAreas.get(0).get("hasRestroom").asBoolean()).isTrue();
        assertThat(sleepAreas.get(0).get("parkingSpaceCount").asInt()).isEqualTo(8);
    }

    @Test
    @DisplayName("pathFormat=polyline 이면 좌표 배열 대신 인코딩된 경로를 내려준다")
    void polylineFormat() throws Exception {
        JsonNode route = getJson("/api/route?start=" + START + "&goal=127.0,36.54&pathFormat=polyline").get(0);

        assertThat(route.has("coordinates")).isFalse();
        assertThat(PolylineCodec.decode(route.get("polyline").asText())).hasSize(PATH.length);
    }

    @Test
    @DisplayName("searchId 로 다시 조회하면 같은 경로를 돌려주고 '다시 보기'로 기록한다")
    void reopenBySearchId() throws Exception {
        long searchId = getJson("/api/route?start=" + START + "&goal=127.0,36.54&startName=출발&goalName=도착")
                .get(0).get("searchId").asLong();

        JsonNode reopened = getJson("/api/route/search?searchId=" + searchId + "&pathFormat=polyline");

        assertThat(reopened).hasSize(1);
        assertThat(reopened.get(0).get("searchId").asLong()).isEqualTo(searchId);
        assertThat(searchRepository.findAll()).extracting(Search::getType)
                .containsExactlyInAnyOrder(SearchType.route, SearchType.recent);
    }

    @Test
    @DisplayName("저장된 경로가 없는 searchId 는 404 ROUTE_EXPIRED 로 응답한다")
    void expiredSearch() throws Exception {
        HttpResponse<String> response = get("/api/route/search?searchId=999999", false);

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(OBJECT_MAPPER.readTree(response.body()).get("code").asText()).isEqualTo("ROUTE_EXPIRED");
    }

    @Test
    @DisplayName("없는 경로의 휴게소를 조회하면 404 ROUTE_NOT_FOUND 로 응답한다")
    void unknownRoute() throws Exception {
        HttpResponse<String> response = get("/api/restarea/route?routeId=999999", false);

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(OBJECT_MAPPER.readTree(response.body()).get("code").asText()).isEqualTo("ROUTE_NOT_FOUND");
    }

    @Test
    @DisplayName("큰 JSON 응답은 gzip 으로 압축해 내려준다")
    void gzipCompression() throws Exception {
        HttpResponse<byte[]> response = httpClient.send(
                HttpRequest.newBuilder(uri("/api/route?start=" + START + "&goal=127.0,36.54"))
                        .header("Accept-Encoding", "gzip")
                        .build(),
                HttpResponse.BodyHandlers.ofByteArray());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Encoding")).hasValue("gzip");
        byte[] decompressed = new GZIPInputStream(new ByteArrayInputStream(response.body())).readAllBytes();
        assertThat(OBJECT_MAPPER.readTree(decompressed).get(0).get("coordinates")).hasSize(PATH.length);
        assertThat(response.body().length).isLessThan(decompressed.length / 3);
    }

    @Test
    @DisplayName("출발지 형식이 잘못되면 네이버를 호출하지 않고 400 VALIDATION_FAILED 로 응답한다")
    void invalidStart() throws Exception {
        HttpResponse<String> response = get("/api/route?start=서울&goal=127.0,36.54", false);

        JsonNode body = OBJECT_MAPPER.readTree(response.body());
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(body.get("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(body.get("message").asText()).contains("출발지");
        verifyNoInteractions(naverRouteService);
    }

    @Test
    @DisplayName("도착지가 없거나, page 가 범위를 벗어나거나, 경유지가 6개 이상이면 400 으로 응답한다")
    void invalidRouteRequests() throws Exception {
        String sixWaypoints = "127.0,36.1|127.0,36.2|127.0,36.3|127.0,36.4|127.0,36.5|127.0,36.6";

        assertThat(get("/api/route?start=" + START, false).statusCode()).isEqualTo(400);
        assertThat(get("/api/route?start=" + START + "&goal=127.0,36.54&page=3", false).statusCode()).isEqualTo(400);
        assertThat(get("/api/route?start=" + START + "&goal=127.0,36.54&waypoints=" + sixWaypoints, false).statusCode()).isEqualTo(400);
        verifyNoInteractions(naverRouteService);
    }

    @Test
    @DisplayName("경유지 5개까지는 허용한다")
    void fiveWaypoints() throws Exception {
        String fiveWaypoints = "127.0,36.1|127.0,36.2|127.0,36.3|127.0,36.4|127.0,36.5";

        assertThat(get("/api/route?start=" + START + "&goal=127.0,36.54&waypoints=" + fiveWaypoints, false).statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("숫자가 아닌 routeId, 누락된 파라미터, 알 수 없는 pathFormat 은 500 이 아니라 400 으로 응답한다")
    void badParameters() throws Exception {
        assertThat(get("/api/restarea/route?routeId=abc", false).statusCode()).isEqualTo(400);
        assertThat(get("/api/restarea/route", false).statusCode()).isEqualTo(400);
        assertThat(get("/api/route?start=" + START + "&goal=127.0,36.54&pathFormat=xml", false).statusCode()).isEqualTo(400);
    }

    @Test
    @DisplayName("빈 검색어로 장소를 검색하면 400 으로 응답한다")
    void blankSearchTerm() throws Exception {
        HttpResponse<String> response = get("/api/place/naver?searchTerm=", false);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(OBJECT_MAPPER.readTree(response.body()).get("message").asText()).isEqualTo("검색어를 입력해 주세요.");
    }

    @Test
    @DisplayName("없는 URL 은 404 로 응답한다")
    void unknownUrl() throws Exception {
        assertThat(get("/api/nothing-here", false).statusCode()).isEqualTo(404);
    }

    private JsonNode getJson(String pathAndQuery) throws Exception {
        HttpResponse<String> response = get(pathAndQuery, true);
        return OBJECT_MAPPER.readTree(response.body());
    }

    private HttpResponse<String> get(String pathAndQuery, boolean expectOk) throws Exception {
        HttpResponse<String> response = httpClient.send(
                HttpRequest.newBuilder(uri(pathAndQuery)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (expectOk) {
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        }
        return response;
    }

    private URI uri(String pathAndQuery) {
        // 한글 파라미터는 new URI(...) 의 다중 인자 생성자로 인코딩한다
        int queryStart = pathAndQuery.indexOf('?');
        String path = queryStart < 0 ? pathAndQuery : pathAndQuery.substring(0, queryStart);
        String query = queryStart < 0 ? null : pathAndQuery.substring(queryStart + 1);
        try {
            return URI.create(new URI("http", null, "localhost", port, path, query, null).toASCIIString());
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static Coordinate[] northboundPath(double lengthMeters, double stepMeters) {
        int steps = (int) (lengthMeters / stepMeters);
        Coordinate[] coordinates = new Coordinate[steps + 1];
        for (int i = 0; i <= steps; i++) {
            double[] latLng = Geo.at(0, stepMeters * i);
            coordinates[i] = new Coordinate(latLng[1], latLng[0]);
        }
        return coordinates;
    }

    private static SleepArea sleepArea(String name, Integer accessBearing, boolean confirmed, double eastMeters, double northMeters) {
        double[] latLng = Geo.at(eastMeters, northMeters);
        return SleepArea.builder()
                .sleepAreaName(name)
                .routeName("테스트선")
                .routeDirection("남기점 + 북종점")
                .accessBearing(accessBearing)
                .directionConfirmed(confirmed)
                .parkingSpaceCount(8)
                .hasRestroom(true)
                .latitude(latLng[0])
                .longitude(latLng[1])
                .build();
    }

    private static RestArea restArea(String name, String direction, Integer accessBearing, double eastMeters, double northMeters) {
        double[] latLng = Geo.at(eastMeters, northMeters);
        return RestArea.builder()
                .name(name)
                .routeName("테스트선")
                .routeDirection(direction)
                .accessBearing(accessBearing)
                .latitude(latLng[0])
                .longitude(latLng[1])
                .build();
    }
}
