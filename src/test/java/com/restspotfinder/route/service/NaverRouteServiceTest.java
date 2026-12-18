package com.restspotfinder.route.service;

import com.restspotfinder.domain.route.controller.request.RouteRequestDTO;
import com.restspotfinder.domain.route.entity.NaverRoute;
import com.restspotfinder.domain.route.enums.RouteOption;
import com.restspotfinder.domain.route.error.RouteErrorCode;
import com.restspotfinder.domain.route.service.NaverRouteService;
import com.restspotfinder.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class NaverRouteServiceTest {
    private static final String URL = "https://naver.test/driving";
    private static final String START = "126.977969,37.566535";
    private static final String GOAL = "129.075642,35.179554";

    private MockRestServiceServer server;
    private NaverRouteService naverRouteService;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        naverRouteService = new NaverRouteService(builder.build(), URL, "id", "secret");
    }

    @Test
    @DisplayName("경유지가 없으면 waypoints 파라미터를 보내지 않고, 인증 헤더와 옵션을 붙여 호출한다")
    void requestWithoutWaypoints() {
        server.expect(requestTo(URL + "?start=" + START + "&goal=" + GOAL + "&option=trafast:traoptimal:tracomfort"))
                .andExpect(header("x-ncp-apigw-api-key-id", "id"))
                .andExpect(header("x-ncp-apigw-api-key", "secret"))
                .andRespond(withSuccess(response("trafast", "traoptimal", "tracomfort"), MediaType.APPLICATION_JSON));

        List<NaverRoute> routes = naverRouteService.getRouteData(request(null, 1));

        server.verify();
        assertThat(routes).extracting(NaverRoute::getOption)
                .containsExactly(RouteOption.fast, RouteOption.optimal, RouteOption.comfort);
        assertThat(routes.get(0).getDistance()).isEqualTo("396015");
        assertThat(routes.get(0).getPath()).hasSize(2);
        assertThat(routes.get(0).getPath()[0].getX()).isEqualTo(126.977969);
    }

    @Test
    @DisplayName("경유지 구분자(|)는 URL 인코딩해서 보낸다")
    void requestWithWaypoints() {
        server.expect(requestTo(URL + "?start=" + START + "&goal=" + GOAL
                        + "&waypoints=127.1,36.8%7C127.3,36.6&option=traavoidtoll:traavoidcaronly"))
                .andRespond(withSuccess(response("traavoidtoll", "traavoidcaronly"), MediaType.APPLICATION_JSON));

        List<NaverRoute> routes = naverRouteService.getRouteData(request("127.1,36.8|127.3,36.6", 2));

        server.verify();
        assertThat(routes).hasSize(2);
    }

    @Test
    @DisplayName("응답에 없는 옵션은 건너뛴다")
    void skipsMissingOption() {
        server.expect(requestTo(URL + "?start=" + START + "&goal=" + GOAL + "&option=trafast:traoptimal:tracomfort"))
                .andRespond(withSuccess(response("trafast", "tracomfort"), MediaType.APPLICATION_JSON));

        List<NaverRoute> routes = naverRouteService.getRouteData(request(null, 1));

        assertThat(routes).extracting(NaverRoute::getOption).containsExactly(RouteOption.fast, RouteOption.comfort);
    }

    @Test
    @DisplayName("네이버가 경로를 만들 수 없다고 응답하면 ROUTE_UNAVAILABLE 예외를 던진다")
    void routeUnavailable() {
        server.expect(requestTo(URL + "?start=" + START + "&goal=" + GOAL + "&option=trafast:traoptimal:tracomfort"))
                .andRespond(withSuccess("{\"code\":1,\"message\":\"출발지와 도착지가 동일합니다.\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> naverRouteService.getRouteData(request(null, 1)))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(RouteErrorCode.ROUTE_UNAVAILABLE));
    }

    @Test
    @DisplayName("네이버 서버 오류는 EXTERNAL_API_ERROR 예외로 바꾼다")
    void serverError() {
        server.expect(requestTo(URL + "?start=" + START + "&goal=" + GOAL + "&option=trafast:traoptimal:tracomfort"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> naverRouteService.getRouteData(request(null, 1)))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(RouteErrorCode.EXTERNAL_API_ERROR));
    }

    private static RouteRequestDTO request(String waypoints, int page) {
        RouteRequestDTO request = new RouteRequestDTO();
        request.setStart(START);
        request.setGoal(GOAL);
        request.setWaypoints(waypoints);
        request.setPage(page);
        return request;
    }

    @Test
    @DisplayName("guide 안내 코드로 고속도로 구간을 만들고, guide 가 없는 옵션은 정보 없음으로 둔다")
    void expresswayRangesFromGuide() {
        String summary = "\"summary\":{\"distance\":1000,\"duration\":60000,\"tollFare\":0,\"fuelPrice\":100}";
        String path = "\"path\":[[127.0,37.0],[127.0,37.01],[127.0,37.02],[127.0,37.03]]";
        String body = "{\"code\":0,\"route\":{"
                + "\"trafast\":[{" + summary + "," + path
                + ",\"guide\":[{\"pointIndex\":1,\"type\":50},{\"pointIndex\":2,\"type\":41},{\"pointIndex\":3,\"type\":88}]}],"
                + "\"traoptimal\":[{" + summary + "," + path + "}]}}";
        server.expect(requestTo(URL + "?start=" + START + "&goal=" + GOAL + "&option=trafast:traoptimal:tracomfort"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        List<NaverRoute> routes = naverRouteService.getRouteData(request(null, 1));

        assertThat(routes).extracting(NaverRoute::getOption).containsExactly(RouteOption.fast, RouteOption.optimal);
        assertThat(routes.get(0).getExpresswayRanges().encode()).isEqualTo("1-3");
        assertThat(routes.get(1).getExpresswayRanges().isKnown()).isFalse();
    }

    private static String response(String... options) {
        StringBuilder routes = new StringBuilder();
        for (String option : options) {
            if (!routes.isEmpty()) {
                routes.append(',');
            }
            routes.append('"').append(option).append("\":[{\"summary\":{\"distance\":396015,\"duration\":15000000,")
                    .append("\"tollFare\":20000,\"fuelPrice\":45000},\"path\":[[126.977969,37.566535],[129.075642,35.179554]]}]");
        }
        return "{\"code\":0,\"message\":\"길찾기를 성공하였습니다.\",\"route\":{" + routes + "}}";
    }
}
