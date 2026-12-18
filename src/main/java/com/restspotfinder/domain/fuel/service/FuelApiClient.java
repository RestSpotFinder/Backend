package com.restspotfinder.domain.fuel.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.restspotfinder.domain.fuel.entity.FuelStation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/** 한국도로공사 휴게소 주유소 가격 API 클라이언트 */
@Slf4j
@Component
public class FuelApiClient {
    private static final int ROWS_PER_PAGE = 100;
    private static final int MAX_PAGE = 4;

    private final RestClient restClient;
    private final String apiUrl;
    private final String apiKey;

    public FuelApiClient(
            RestClient externalApiRestClient,
            @Value("${ex.api.url:https://data.ex.co.kr/openapi/business/curStateStation}") String apiUrl,
            @Value("${ex.api.key}") String apiKey) {
        this.restClient = externalApiRestClient;
        this.apiUrl = apiUrl;
        this.apiKey = apiKey;
    }

    /**
     * 전체 주유소 가격을 페이지 단위로 모두 가져온다.
     * 중간 페이지에서 실패하면 그때까지 모은 데이터만 돌려준다.
     */
    public List<FuelStation> fetchAll() {
        List<FuelStation> result = new ArrayList<>();
        for (int pageNo = 1; pageNo <= MAX_PAGE; pageNo++) {
            JsonNode list = fetchPage(pageNo);
            if (list == null || !list.isArray() || list.isEmpty()) {
                break;
            }
            for (JsonNode node : list) {
                result.add(FuelStation.from(node));
            }
        }
        return result;
    }

    private JsonNode fetchPage(int pageNo) {
        URI uri = UriComponentsBuilder.fromHttpUrl(apiUrl)
                .queryParam("key", apiKey)
                .queryParam("type", "json")
                .queryParam("pageNo", pageNo)
                .queryParam("numOfRows", ROWS_PER_PAGE)
                .build()
                .encode()
                .toUri();
        try {
            JsonNode body = restClient.get().uri(uri).retrieve().body(JsonNode.class);
            return body == null ? null : body.path("list");
        } catch (RestClientException e) {
            // 인증키가 쿼리 문자열에 들어 있으므로 URI 는 로그에 남기지 않는다
            log.error("주유소 가격 API 호출 실패 (page {}): {}", pageNo, e.getClass().getSimpleName());
            return null;
        }
    }
}
