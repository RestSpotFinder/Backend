package com.restspotfinder.fuel;

import com.restspotfinder.domain.fuel.controller.FuelController;
import com.restspotfinder.domain.fuel.service.FuelService;
import com.restspotfinder.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class FuelControllerTest {
    @Mock
    private FuelService fuelService;

    @Test
    @DisplayName("관리자 토큰 설정이 비어 있으면 어떤 헤더로도 갱신할 수 없다")
    void disabledWithoutConfig() {
        FuelController controller = new FuelController(fuelService, "");

        assertForbidden(() -> controller.updateFuelStations(null));
        assertForbidden(() -> controller.updateFuelStations(""));
        then(fuelService).should(never()).updateFuelStationsFromApi();
    }

    @Test
    @DisplayName("헤더가 없거나 토큰이 다르면 403, 같으면 갱신한다")
    void requiresMatchingToken() {
        FuelController controller = new FuelController(fuelService, "secret-token");

        assertForbidden(() -> controller.updateFuelStations(null));
        assertForbidden(() -> controller.updateFuelStations("secret-tokeN"));
        then(fuelService).should(never()).updateFuelStationsFromApi();

        assertThat(controller.updateFuelStations("secret-token").getStatusCode().value()).isEqualTo(200);
        then(fuelService).should().updateFuelStationsFromApi();
    }

    private static void assertForbidden(Runnable call) {
        assertThatThrownBy(call::run)
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode().getHttpStatus().value()).isEqualTo(403));
    }
}
