package com.restspotfinder.route.service;

import com.restspotfinder.domain.route.entity.KakaoRoute;
import com.restspotfinder.domain.route.error.RouteErrorCode;
import com.restspotfinder.domain.route.service.KakaoRouteService;
import com.restspotfinder.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KakaoRouteServiceTest {
    private static final String URL = "https://kakao.test/v1/directions";
    private static final String START = "127.1293,37.4321";
    private static final String GOAL = "129.0414,35.1151";

    private MockRestServiceServer server;
    private KakaoRouteService kakaoRouteService;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        kakaoRouteService = new KakaoRouteService(builder.build(), URL, "rest-key");
    }

    @Test
    @DisplayName("출발지·도착지·우선순위를 붙이고 KakaoAK 인증 헤더로 호출한다")
    void request() {
        server.expect(requestTo(URL + "?origin=" + START + "&destination=" + GOAL
                        + "&priority=RECOMMEND&alternatives=false&summary=false"))
                .andExpect(header("Authorization", "KakaoAK rest-key"))
                .andRespond(withSuccess(response(route(0)), MediaType.APPLICATION_JSON));

        List<KakaoRoute> routes = kakaoRouteService.getRoutes(START, GOAL, null, "RECOMMEND", false);

        server.verify();
        assertThat(routes).hasSize(1);
        KakaoRoute route = routes.get(0);
        assertThat(route.priority()).isEqualTo("RECOMMEND");
        assertThat(route.distanceMeters()).isEqualTo(396015);
        assertThat(route.durationSeconds()).isEqualTo(15000);
        assertThat(route.tollFare()).isEqualTo(20000);
    }

    @Test
    @DisplayName("도로마다 나뉜 vertexes 를 이어 경로 하나로 만들고, 도로 경계에서 겹치는 좌표는 한 번만 넣는다")
    void flattensVertexes() {
        server.expect(requestTo(URL + "?origin=" + START + "&destination=" + GOAL
                        + "&priority=TIME&alternatives=false&summary=false"))
                .andRespond(withSuccess(response(route(0)), MediaType.APPLICATION_JSON));

        KakaoRoute route = kakaoRouteService.getRoutes(START, GOAL, null, "TIME", false).get(0);

        assertThat(route.path()).hasSize(3);
        assertThat(route.path()[0].getX()).isEqualTo(127.1293);
        assertThat(route.path()[0].getY()).isEqualTo(37.4321);
        assertThat(route.path()[2].getX()).isEqualTo(129.0414);
        assertThat(route.roadNames()).containsExactly("성남대로", "경부고속도로");
    }

    @Test
    @DisplayName("경유지 구분자(|)는 URL 인코딩해서 보낸다")
    void waypoints() {
        server.expect(requestTo(URL + "?origin=" + START + "&destination=" + GOAL
                        + "&waypoints=127.1,36.8%7C127.3,36.6&priority=RECOMMEND&alternatives=false&summary=false"))
                .andRespond(withSuccess(response(route(0)), MediaType.APPLICATION_JSON));

        kakaoRouteService.getRoutes(START, GOAL, "127.1,36.8|127.3,36.6", "RECOMMEND", false);

        server.verify();
    }

    @Test
    @DisplayName("대안 경로 중 실패한 경로는 건너뛴다")
    void skipsFailedAlternatives() {
        server.expect(requestTo(URL + "?origin=" + START + "&destination=" + GOAL
                        + "&priority=RECOMMEND&alternatives=true&summary=false"))
                .andRespond(withSuccess(response(route(0), route(104), route(0)), MediaType.APPLICATION_JSON));

        assertThat(kakaoRouteService.getRoutes(START, GOAL, null, "RECOMMEND", true)).hasSize(2);
    }

    @Test
    @DisplayName("모든 경로가 실패하면 ROUTE_UNAVAILABLE 예외를 던진다")
    void routeUnavailable() {
        server.expect(requestTo(URL + "?origin=" + START + "&destination=" + GOAL
                        + "&priority=RECOMMEND&alternatives=false&summary=false"))
                .andRespond(withSuccess(response(
                        "{\"result_code\":104,\"result_msg\":\"출발지와 도착지가 5 m 이내로 설정된 경우 경로를 탐색할 수 없음\"}"),
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> kakaoRouteService.getRoutes(START, GOAL, null, "RECOMMEND", false))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(RouteErrorCode.ROUTE_UNAVAILABLE));
    }

    @Test
    @DisplayName("인증 실패·쿼터 초과 같은 HTTP 오류는 EXTERNAL_API_ERROR 예외로 바꾼다")
    void httpError() {
        server.expect(requestTo(URL + "?origin=" + START + "&destination=" + GOAL
                        + "&priority=RECOMMEND&alternatives=false&summary=false"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":-401,\"msg\":\"InvalidAccessToken\"}"));

        assertThatThrownBy(() -> kakaoRouteService.getRoutes(START, GOAL, null, "RECOMMEND", false))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(RouteErrorCode.EXTERNAL_API_ERROR));
    }

    private static String response(String... routes) {
        return "{\"trans_id\":\"t\",\"routes\":[" + String.join(",", routes) + "]}";
    }

    private static String route(int resultCode) {
        if (resultCode != 0) {
            return "{\"result_code\":" + resultCode + ",\"result_msg\":\"실패\"}";
        }
        return """
                {"result_code":0,"result_msg":"길찾기 성공",
                 "summary":{"priority":"RECOMMEND","fare":{"taxi":300000,"toll":20000},"distance":396015,"duration":15000},
                 "sections":[{"distance":396015,"duration":15000,"roads":[
                   {"name":"성남대로","distance":1000,"duration":100,"vertexes":[127.1293,37.4321,127.2,37.3]},
                   {"name":"경부고속도로","distance":395015,"duration":14900,"vertexes":[127.2,37.3,129.0414,35.1151]}
                 ]}]}""";
    }
}
