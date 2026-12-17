package com.restspotfinder.domain.place.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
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

/** NAVER Developers 지역 검색 API 클라이언트 */
@Slf4j
@Component
public class NaverPlaceService {
    private static final int DISPLAY_COUNT = 5;

    private final ApiCountService apiCountService;
    private final RestClient restClient;
    private final String searchUrl;
    private final String clientId;
    private final String clientSecret;

    public NaverPlaceService(
            ApiCountService apiCountService,
            RestClient externalApiRestClient,
            @Value("${naver.developers.search-url}") String searchUrl,
            @Value("${naver.developers.client-id}") String clientId,
            @Value("${naver.developers.client-secret}") String clientSecret) {
        this.apiCountService = apiCountService;
        this.restClient = externalApiRestClient;
        this.searchUrl = searchUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public List<NaverPlace> getPlaceListBySearchTerm(String searchTerm) {
        apiCountService.checkPlaceSearchCount(LocalDate.now());

        URI uri = UriComponentsBuilder.fromHttpUrl(searchUrl)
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
        try {
            JsonNode body = restClient.get()
                    .uri(uri)
                    .header("X-Naver-Client-Id", clientId)
                    .header("X-Naver-Client-Secret", clientSecret)
                    .retrieve()
                    .body(JsonNode.class);
            if (body == null) {
                throw new BusinessException(PlaceErrorCode.EXTERNAL_API_ERROR);
            }
            return body;
        } catch (RestClientException e) {
            log.error("네이버 장소 검색 API 호출 실패: {}", e.getMessage());
            throw new BusinessException(PlaceErrorCode.EXTERNAL_API_ERROR, e);
        }
    }
}
