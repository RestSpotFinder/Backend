package com.restspotfinder.scheduler;

import com.restspotfinder.domain.fuel.service.FuelService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * 매일 09:00 에 주유소 가격을 갱신한다.
 * 실패하면 10분 뒤에 다시 시도하고, 재시도까지 3번 모두 실패하면 다음 날 09:00 정기 실행으로 넘긴다.
 * <p>
 * 재시도는 스레드를 재워 기다리지 않고 TaskScheduler 에 예약한다. 스케줄러 스레드가 하나라서,
 * 재워 두면 그동안 다른 정기 작업(경로 정리 등)이 밀린다.
 * 예약된 재시도는 메모리에만 있으므로 그 사이 서버가 재시작되면 사라진다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FuelScheduler {
    static final Duration RETRY_DELAY = Duration.ofMinutes(10);
    static final int MAX_RETRIES = 3;

    private final FuelService fuelService;
    private final TaskScheduler taskScheduler;

    @Scheduled(cron = "0 0 9 * * *", zone = "Asia/Seoul")
    public void updateFuelStationDaily() {
        attempt(0);
    }

    /** retry 는 지금이 몇 번째 재시도인지 (정기 실행은 0) */
    void attempt(int retry) {
        try {
            fuelService.updateFuelStationsFromApi();
        } catch (RuntimeException e) {
            if (retry >= MAX_RETRIES) {
                log.error("주유소 가격 갱신이 재시도 {}번까지 모두 실패해 다음 정기 실행으로 넘깁니다", MAX_RETRIES);
                return;
            }
            int next = retry + 1;
            log.warn("주유소 가격 갱신 실패, {}분 뒤 재시도합니다 ({}/{})", RETRY_DELAY.toMinutes(), next, MAX_RETRIES);
            taskScheduler.schedule(() -> attempt(next), Instant.now().plus(RETRY_DELAY));
        }
    }
}
