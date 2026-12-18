package com.restspotfinder.scheduler;

import com.restspotfinder.domain.fuel.error.FuelErrorCode;
import com.restspotfinder.domain.fuel.service.FuelService;
import com.restspotfinder.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.TaskScheduler;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class FuelSchedulerTest {
    private static final BusinessException FAILURE = new BusinessException(FuelErrorCode.UPDATE_FAILED);

    @Mock
    private FuelService fuelService;
    @Mock
    private TaskScheduler taskScheduler;
    @InjectMocks
    private FuelScheduler fuelScheduler;

    @Test
    @DisplayName("갱신에 성공하면 재시도를 예약하지 않는다")
    void success() {
        fuelScheduler.updateFuelStationDaily();

        then(fuelService).should().updateFuelStationsFromApi();
        then(taskScheduler).should(never()).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    @DisplayName("실패하면 10분 뒤로 재시도를 예약하고, 재시도가 성공하면 더 예약하지 않는다")
    void retryThenSuccess() {
        willThrow(FAILURE).willDoNothing().given(fuelService).updateFuelStationsFromApi();

        Instant before = Instant.now();
        fuelScheduler.updateFuelStationDaily();
        Instant after = Instant.now();

        ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
        ArgumentCaptor<Instant> at = ArgumentCaptor.forClass(Instant.class);
        then(taskScheduler).should().schedule(task.capture(), at.capture());
        assertThat(at.getValue()).isBetween(before.plus(FuelScheduler.RETRY_DELAY), after.plus(FuelScheduler.RETRY_DELAY));

        task.getValue().run();

        then(fuelService).should(times(2)).updateFuelStationsFromApi();
        then(taskScheduler).should(times(1)).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    @DisplayName("계속 실패하면 재시도 3번 뒤 멈추고 다음 날 정기 실행으로 넘긴다")
    void giveUpAfterThreeRetries() {
        willThrow(FAILURE).given(fuelService).updateFuelStationsFromApi();
        ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);

        fuelScheduler.updateFuelStationDaily();
        for (int retry = 1; retry <= FuelScheduler.MAX_RETRIES; retry++) {
            then(taskScheduler).should(times(retry)).schedule(task.capture(), any(Instant.class));
            task.getValue().run();
        }

        // 정기 실행 1번 + 재시도 3번
        then(fuelService).should(times(1 + FuelScheduler.MAX_RETRIES)).updateFuelStationsFromApi();
        then(taskScheduler).should(times(FuelScheduler.MAX_RETRIES)).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    @DisplayName("다음 날 정기 실행은 재시도 횟수를 처음부터 다시 센다")
    void nextDayStartsOver() {
        willThrow(FAILURE).given(fuelService).updateFuelStationsFromApi();
        fuelScheduler.attempt(FuelScheduler.MAX_RETRIES);
        then(taskScheduler).should(never()).schedule(any(Runnable.class), any(Instant.class));

        fuelScheduler.updateFuelStationDaily();

        then(taskScheduler).should(times(1)).schedule(any(Runnable.class), any(Instant.class));
    }
}
