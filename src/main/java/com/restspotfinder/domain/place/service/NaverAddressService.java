package com.restspotfinder.domain.place.service;

import com.fasterxml.jackson.databind.JsonNode;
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
import java.util.ArrayList;
import java.util.List;

/** NAVER Cloud Platform Geocoding API 클라이언트 */
@Slf4j
@Component
public class NaverAddressService {
    private final ApiCountService apiCountService;
    private final RestClient restClient;
    private final String geocodeUrl;
    private final String clientId;
    private final String clientSecret;

    public NaverAddressService(
            ApiCountService apiCountService,
            RestClient externalApiRestClient,
            @Value("${naver.cloud-platform.geocode-url}") String geocodeUrl,
            @Value("${naver.cloud-platform.client-id}") String clientId,
            @Value("${naver.cloud-platform.client-secret}") String clientSecret) {
        this.apiCountService = apiCountService;
        this.restClient = externalApiRestClient;
        this.geocodeUrl = geocodeUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public List<NaverPlace> getPlaceListByAddress(String address) {
        apiCountService.checkAddressSearchCount(LocalDate.now());

        URI uri = UriComponentsBuilder.fromHttpUrl(geocodeUrl)
                .queryParam("query", "{query}")
                .encode()
                .buildAndExpand(address)
                .toUri();

        List<NaverPlace> naverPlaceList = new ArrayList<>();
        JsonNode addressesNode = request(uri).path("addresses");
        if (addressesNode.isArray()) {
            for (JsonNode addressNode : addressesNode) {
                naverPlaceList.add(NaverPlace.fromJsonNode(addressNode));
            }
        }
        return naverPlaceList;
    }

    private JsonNode request(URI uri) {
        try {
            JsonNode body = restClient.get()
                    .uri(uri)
                    .header("x-ncp-apigw-api-key-id", clientId)
                    .header("x-ncp-apigw-api-key", clientSecret)
                    .retrieve()
                    .body(JsonNode.class);
            if (body == null) {
                throw new BusinessException(PlaceErrorCode.EXTERNAL_API_ERROR);
            }
            return body;
        } catch (RestClientException e) {
            log.error("네이버 주소 검색 API 호출 실패: {}", e.getMessage());
            throw new BusinessException(PlaceErrorCode.EXTERNAL_API_ERROR, e);
        }
    }
}
