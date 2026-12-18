package com.restspotfinder.fuel;

import com.restspotfinder.domain.fuel.entity.FuelStation;
import com.restspotfinder.domain.fuel.entity.FuelUpdateHistory;
import com.restspotfinder.domain.fuel.repository.FuelStationRepository;
import com.restspotfinder.domain.fuel.repository.FuelUpdateHistoryRepository;
import com.restspotfinder.domain.fuel.service.FuelApiClient;
import com.restspotfinder.domain.fuel.service.FuelService;
import com.restspotfinder.exception.BusinessException;
import com.restspotfinder.support.PostgisTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.RestClientException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

/**
 * 실제 DB 에 커밋되는 결과로 확인한다. 특히 실패 이력이 예외와 함께 롤백되지 않는지 본다.
 */
@Import(FuelService.class)
class FuelServiceTest extends PostgisTestSupport {
    @Autowired
    private FuelService fuelService;
    @Autowired
    private FuelStationRepository fuelStationRepository;
    @Autowired
    private FuelUpdateHistoryRepository fuelUpdateHistoryRepository;
    @MockitoBean
    private FuelApiClient fuelApiClient;

    @BeforeEach
    void clear() {
        fuelStationRepository.deleteAll();
        fuelUpdateHistoryRepository.deleteAll();
    }

    @Test
    @DisplayName("받아온 주유소를 저장하고 이번 갱신 시각을 찍은 뒤 성공 이력을 남긴다")
    void success() {
        given(fuelApiClient.fetchAll()).willReturn(List.of(station("B00001", "1,700원"), station("B00002", "1,800원")));

        fuelService.updateFuelStationsFromApi();

        FuelUpdateHistory history = onlyHistory();
        assertThat(history.getIsSuccess()).isTrue();
        assertThat(history.getUpdatedCount()).isEqualTo(2);
        assertThat(fuelStationRepository.findAll())
                .hasSize(2)
                .allSatisfy(station -> assertThat(station.getUpdatedAt()).isEqualTo(history.getUpdateStartedAt()));
    }

    @Test
    @DisplayName("이번 응답에서 빠진 주유소는 갱신 시각이 예전 그대로 남는다")
    void missingStationKeepsOldTime() {
        given(fuelApiClient.fetchAll()).willReturn(List.of(station("B00001", "1,700원"), station("B00002", "1,800원")));
        fuelService.updateFuelStationsFromApi();
        given(fuelApiClient.fetchAll()).willReturn(List.of(station("B00001", "1,710원")));
        fuelService.updateFuelStationsFromApi();

        FuelStation kept = fuelStationRepository.findById("B00001").orElseThrow();
        FuelStation dropped = fuelStationRepository.findById("B00002").orElseThrow();
        assertThat(kept.getGasolinePrice()).isEqualTo("1,710원");
        assertThat(dropped.getUpdatedAt()).isBefore(kept.getUpdatedAt());
    }

    @Test
    @DisplayName("API 가 빈 목록을 주면 API_DATA_EMPTY 를 던지고 실패 이력이 커밋된다")
    void emptyResponse() {
        given(fuelApiClient.fetchAll()).willReturn(List.of());

        assertThatThrownBy(() -> fuelService.updateFuelStationsFromApi())
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode().getCode()).isEqualTo("FUEL_API_DATA_EMPTY"));

        FuelUpdateHistory history = onlyHistory();
        assertThat(history.getIsSuccess()).isFalse();
        assertThat(history.getUpdatedCount()).isZero();
    }

    @Test
    @DisplayName("API 호출이 실패하면 UPDATE_FAILED 를 던지고 실패 이력이 커밋되며 기존 가격은 그대로다")
    void clientFailure() {
        fuelStationRepository.save(station("B00001", "1,700원"));
        given(fuelApiClient.fetchAll()).willThrow(new RestClientException("timeout"));

        assertThatThrownBy(() -> fuelService.updateFuelStationsFromApi())
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode().getCode()).isEqualTo("FUEL_UPDATE_FAILED"));

        assertThat(onlyHistory().getIsSuccess()).isFalse();
        assertThat(fuelStationRepository.findById("B00001").orElseThrow().getGasolinePrice()).isEqualTo("1,700원");
    }

    private FuelUpdateHistory onlyHistory() {
        List<FuelUpdateHistory> all = fuelUpdateHistoryRepository.findAll();
        assertThat(all).hasSize(1);
        return all.get(0);
    }

    private static FuelStation station(String code, String gasolinePrice) {
        return FuelStation.builder()
                .serviceAreaCode(code)
                .serviceAreaName(code + "주유소")
                .gasolinePrice(gasolinePrice)
                .diselPrice("1,600원")
                .lpgPrice("X")
                .build();
    }
}
