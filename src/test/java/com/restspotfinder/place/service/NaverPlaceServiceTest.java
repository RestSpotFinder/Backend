package com.restspotfinder.place.service;

import com.restspotfinder.domain.apicount.service.ApiCountService;
import com.restspotfinder.domain.place.entity.NaverPlace;
import com.restspotfinder.domain.place.error.PlaceErrorCode;
import com.restspotfinder.domain.place.service.NaverAddressService;
import com.restspotfinder.domain.place.service.NaverPlaceService;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class NaverPlaceServiceTest {
    private static final String SEARCH_URL = "https://naver.test/search/v1/local";
    private static final String GEOCODE_URL = "https://naver.test/geocode";

    private MockRestServiceServer server;
    private ApiCountService apiCountService;
    private NaverPlaceService naverPlaceService;
    private NaverAddressService naverAddressService;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        RestClient restClient = builder.build();
        apiCountService = mock(ApiCountService.class);
        naverPlaceService = new NaverPlaceService(apiCountService, restClient, SEARCH_URL, "id", "secret");
        naverAddressService = new NaverAddressService(apiCountService, restClient, GEOCODE_URL, "id", "secret");
    }

    @Test
    @DisplayName("NAVER API HUB 인증 헤더로 검색어를 URL 인코딩해 호출하고 HTML 태그·좌표 형식을 정리해 돌려준다")
    void searchPlaces() {
        // "서울역 & 시청" → 공백과 & 가 인코딩되어 하나의 query 값으로 전달되어야 한다
        server.expect(requestTo("https://naver.test/search/v1/local?display=5&query=%EC%84%9C%EC%9A%B8%EC%97%AD%20%26%20%EC%8B%9C%EC%B2%AD"))
                .andExpect(header("X-NCP-APIGW-API-KEY-ID", "id"))
                .andExpect(header("X-NCP-APIGW-API-KEY", "secret"))
                .andRespond(withSuccess("""
                        {"items":[{"title":"<b>서울역</b>","link":"","category":"교통,수송>기차역","description":"",
                        "telephone":"","address":"서울특별시 용산구 동자동 43-205","roadAddress":"서울특별시 용산구 한강대로 405",
                        "mapx":"1269706069","mapy":"375549948"}]}
                        """, MediaType.APPLICATION_JSON));

        List<NaverPlace> places = naverPlaceService.getPlaceListBySearchTerm("서울역 & 시청");

        server.verify();
        verify(apiCountService).checkPlaceSearchCount(any());
        assertThat(places).hasSize(1);
        assertThat(places.get(0).getTitle()).isEqualTo("서울역");
        assertThat(places.get(0).getMapX()).isEqualTo("126.9706069");
        assertThat(places.get(0).getMapY()).isEqualTo("37.5549948");
        assertThat(places.get(0).getCategory()).isEqualTo("기차역");
    }

    @Test
    @DisplayName("API HUB 는 JSON 을 text/plain 으로 보내므로 Content-Type 과 상관없이 JSON 으로 읽는다")
    void textPlainJson() {
        server.expect(queryParam("display", "5"))
                .andRespond(withSuccess("""
                        {"items":[{"title":"<b>부산역<\\/b> (고속철도)","link":"","category":"기차,철도>KTX정차역","description":"",
                        "telephone":"","address":"부산광역시 동구 초량동 1187-1","roadAddress":"부산광역시 동구 중앙대로 206",
                        "mapx":"1290416007","mapy":"351151869"}]}
                        """, MediaType.parseMediaType("text/plain;charset=UTF-8")));

        NaverPlace place = naverPlaceService.getPlaceListBySearchTerm("부산역").get(0);

        assertThat(place.getTitle()).isEqualTo("부산역 (고속철도)");
        assertThat(place.getMapX()).isEqualTo("129.0416007");
        assertThat(place.getMapY()).isEqualTo("35.1151869");
    }

    @Test
    @DisplayName("좌표가 소수 형식으로 오면 그대로 쓴다")
    void decimalCoordinates() {
        server.expect(queryParam("display", "5"))
                .andRespond(withSuccess("""
                        {"items":[{"title":"서울역","link":"","category":"교통,수송>기차역","description":"",
                        "telephone":"","address":"","roadAddress":"","mapx":"126.9706069","mapy":"37.5549948"}]}
                        """, MediaType.APPLICATION_JSON));

        NaverPlace place = naverPlaceService.getPlaceListBySearchTerm("서울역").get(0);

        assertThat(place.getMapX()).isEqualTo("126.9706069");
        assertThat(place.getMapY()).isEqualTo("37.5549948");
    }

    @Test
    @DisplayName("검색 결과가 없으면 빈 목록을 돌려준다")
    void noItems() {
        server.expect(queryParam("display", "5"))
                .andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));

        assertThat(naverPlaceService.getPlaceListBySearchTerm("없는장소")).isEmpty();
    }

    @Test
    @DisplayName("장소 검색 API 오류는 PLACE_EXTERNAL_API_ERROR 예외로 바꾼다")
    void searchError() {
        server.expect(queryParam("display", "5")).andRespond(withServerError());

        assertThatThrownBy(() -> naverPlaceService.getPlaceListBySearchTerm("서울역"))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(PlaceErrorCode.EXTERNAL_API_ERROR));
    }

    @Test
    @DisplayName("주소 검색은 도로명 주소를 이름으로, 좌표를 그대로 돌려준다")
    void searchAddress() {
        server.expect(requestTo("https://naver.test/geocode?query=%EC%A0%95%EC%9E%90%EB%8F%99%20178-1"))
                .andExpect(header("x-ncp-apigw-api-key-id", "id"))
                .andRespond(withSuccess("""
                        {"status":"OK","addresses":[{"roadAddress":"경기도 성남시 분당구 불정로 6 NAVER그린팩토리",
                        "jibunAddress":"경기도 성남시 분당구 정자동 178-1 NAVER그린팩토리","x":"127.1052310","y":"37.3595158"}]}
                        """, MediaType.APPLICATION_JSON));

        List<NaverPlace> places = naverAddressService.getPlaceListByAddress("정자동 178-1");

        server.verify();
        verify(apiCountService).checkAddressSearchCount(any());
        assertThat(places).hasSize(1);
        assertThat(places.get(0).getTitle()).isEqualTo("경기도 성남시 분당구 불정로 6 NAVER그린팩토리");
        assertThat(places.get(0).getMapX()).isEqualTo("127.1052310");
        assertThat(places.get(0).getMapY()).isEqualTo("37.3595158");
    }
}
