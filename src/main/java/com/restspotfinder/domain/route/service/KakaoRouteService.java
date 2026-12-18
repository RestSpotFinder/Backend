package com.restspotfinder.domain.route.service;

import com.restspotfinder.domain.route.entity.KakaoRoute;
import com.restspotfinder.domain.route.error.RouteErrorCode;
import com.restspotfinder.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.util.List;
import java.util.stream.StreamSupport;

/**
 * 카카오모빌리티 자동차 길찾기 API 클라이언트.
 * <p>
 * 아직 경로 검색 API 에는 연결하지 않았다. 네이버 경로와 비교하는 테스트에서 먼저 쓴다.
 */
@Slf4j
@Service
public class KakaoRouteService {
    private static final int SUCCESS_CODE = 0;

    private final RestClient restClient;
    private final String directionsUrl;
    private final String restApiKey;

    public KakaoRouteService(
            RestClient externalApiRestClient,
            @Value("${kakao.mobility.directions-url:https://apis-navi.kakaomobility.com/v1/directions}") String directionsUrl,
            @Value("${kakao.rest-api-key:}") String restApiKey) {
        this.restClient = externalApiRestClient;
        this.directionsUrl = directionsUrl;
        this.restApiKey = restApiKey;
    }

    /**
     * @param start        출발지 "경도,위도"
     * @param goal         도착지 "경도,위도"
     * @param waypoints    경유지 "경도,위도" 를 | 로 이은 값, 최대 5개. 없으면 null
     * @param priority     RECOMMEND / TIME / DISTANCE
     * @param alternatives 대안 경로도 받을지
     */
    public List<KakaoRoute> getRoutes(String start, String goal, String waypoints, String priority, boolean alternatives) {
        JsonNode result = request(uri(start, goal, waypoints, priority, alternatives));

        List<KakaoRoute> routes = result == null ? List.of() : StreamSupport.stream(result.path("routes").spliterator(), false)
                .filter(route -> route.path("result_code").asInt(-1) == SUCCESS_CODE)
                .map(KakaoRoute::from)
                .toList();

        if (routes.isEmpty()) {
            String reason = result == null ? "응답 없음" : result.path("routes").path(0).path("result_msg").asString("");
            log.warn("카카오 경로 탐색 실패: {}", reason);
            throw new BusinessException(RouteErrorCode.ROUTE_UNAVAILABLE);
        }
        return routes;
    }

    private URI uri(String start, String goal, String waypoints, String priority, boolean alternatives) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(directionsUrl)
                .queryParam("origin", start)
                .queryParam("destination", goal);
        if (waypoints != null && !waypoints.isBlank()) {
            builder.queryParam("waypoints", waypoints);
        }
        return builder
                .queryParam("priority", priority)
                .queryParam("alternatives", alternatives)
                .queryParam("summary", false)
                .build()
                .encode()
                .toUri();
    }

    private JsonNode request(URI uri) {
        try {
            return restClient.get()
                    .uri(uri)
                    .header("Authorization", "KakaoAK " + restApiKey)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException e) {
            log.error("카카오 경로 API 호출 실패: {}", e.getMessage());
            throw new BusinessException(RouteErrorCode.EXTERNAL_API_ERROR, e);
        }
    }
}
