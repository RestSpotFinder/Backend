package com.restspotfinder.domain.place.service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import com.restspotfinder.domain.apicount.service.ApiCountService;
import com.restspotfinder.domain.place.entity.NaverPlace;
import com.restspotfinder.domain.place.error.PlaceErrorCode;
import com.restspotfinder.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

/**
 * NAVER API HUB 지역 검색 API 클라이언트.
 * <p>
 * 개발자센터(openapi.naver.com) 검색 API 는 2026-07-31 부터 신규 신청이 막혀 NAVER API HUB 로 옮겼다.
 * 개발자센터 키는 쓸 수 없고 NAVER API HUB 에서 받은 키를 쓴다.
 */
@Slf4j
@Component
public class NaverPlaceService {
    private static final int DISPLAY_COUNT = 5;
    private static final ObjectMapper JSON = new ObjectMapper();

    private final ApiCountService apiCountService;
    private final RestClient restClient;
    private final String searchUrl;
    private final String clientId;
    private final String clientSecret;

    public NaverPlaceService(
            ApiCountService apiCountService,
            RestClient externalApiRestClient,
            @Value("${naver.api-hub.local-search-url:https://naverapihub.apigw.ntruss.com/search/v1/local}") String searchUrl,
            @Value("${naver.api-hub.client-id}") String clientId,
            @Value("${naver.api-hub.client-secret}") String clientSecret) {
        this.apiCountService = apiCountService;
        this.restClient = externalApiRestClient;
        this.searchUrl = searchUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public List<NaverPlace> getPlaceListBySearchTerm(String searchTerm) {
        apiCountService.checkPlaceSearchCount(LocalDate.now());

        URI uri = UriComponentsBuilder.fromUriString(searchUrl)
                .queryParam("display", DISPLAY_COUNT)
                .queryParam("query", "{query}")
                .encode()
                .buildAndExpand(searchTerm)
                .toUri();

        JsonNode items = request(uri).path("items");
        if (!items.isArray()) {
            return List.of();
        }
        return NaverPlace.fromArray((ArrayNode) items);
    }

    private JsonNode request(URI uri) {
        String body;
        try {
            // API HUB 는 JSON 을 text/plain 으로 보내므로 문자열로 받아 직접 파싱한다
            body = restClient.get()
                    .uri(uri)
                    .header("X-NCP-APIGW-API-KEY-ID", clientId)
                    .header("X-NCP-APIGW-API-KEY", clientSecret)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException e) {
            log.error("네이버 장소 검색 API 호출 실패: {}", e.getMessage());
            throw new BusinessException(PlaceErrorCode.EXTERNAL_API_ERROR, e);
        }
        if (body == null || body.isBlank()) {
            throw new BusinessException(PlaceErrorCode.EXTERNAL_API_ERROR);
        }
        try {
            return JSON.readTree(body);
        } catch (JacksonException e) {
            log.error("네이버 장소 검색 응답을 읽지 못함: {}", e.getMessage());
            throw new BusinessException(PlaceErrorCode.EXTERNAL_API_ERROR, e);
        }
    }
}
