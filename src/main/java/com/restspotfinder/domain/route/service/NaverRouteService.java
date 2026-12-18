package com.restspotfinder.domain.route.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.restspotfinder.domain.route.controller.request.RouteRequestDTO;
import com.restspotfinder.domain.route.entity.NaverRoute;
import com.restspotfinder.domain.route.enums.RouteOption;
import com.restspotfinder.domain.route.error.RouteErrorCode;
import com.restspotfinder.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.URI;
import java.util.List;

/** NAVER Cloud Platform Directions 5 API 클라이언트 */
@Slf4j
@Service
public class NaverRouteService {
    private static final int SUCCESS_CODE = 0;

    private final RestClient restClient;
    private final String directionsUrl;
    private final String clientId;
    private final String clientSecret;

    public NaverRouteService(
            RestClient externalApiRestClient,
            @Value("${naver.cloud-platform.direct5-url}") String directionsUrl,
            @Value("${naver.cloud-platform.client-id}") String clientId,
            @Value("${naver.cloud-platform.client-secret}") String clientSecret) {
        this.restClient = externalApiRestClient;
        this.directionsUrl = directionsUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public List<NaverRoute> getRouteData(RouteRequestDTO routeRequestDTO) {
        List<RouteOption> routeOptions = RouteOption.getOptionList(routeRequestDTO.getPage());
        JsonNode resultNode = request(routeRequestDTO.toDirectionsUri(directionsUrl));

        // code 0 이 아니면 경로를 만들 수 없는 요청이다 (출발지=도착지, 도로 주변이 아님, 경로 없음 등)
        if (resultNode == null || resultNode.path("code").asInt(-1) != SUCCESS_CODE) {
            String reason = resultNode == null ? "응답 없음" : resultNode.path("message").asText("");
            log.warn("네이버 경로 탐색 실패: {}", reason);
            throw new BusinessException(RouteErrorCode.ROUTE_UNAVAILABLE);
        }

        List<NaverRoute> naverRoutes = NaverRoute.fromList(resultNode, routeOptions);
        if (naverRoutes.isEmpty()) {
            throw new BusinessException(RouteErrorCode.ROUTE_UNAVAILABLE);
        }
        return naverRoutes;
    }

    private JsonNode request(URI uri) {
        try {
            return restClient.get()
                    .uri(uri)
                    .header("x-ncp-apigw-api-key-id", clientId)
                    .header("x-ncp-apigw-api-key", clientSecret)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException e) {
            log.error("네이버 경로 API 호출 실패: {}", e.getMessage());
            throw new BusinessException(RouteErrorCode.EXTERNAL_API_ERROR, e);
        }
    }
}
