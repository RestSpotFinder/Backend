package com.restspotfinder.scheduler;

import com.restspotfinder.domain.route.service.RouteRetentionService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class RouteCleanupScheduler {
    private final RouteRetentionService routeRetentionService;

    /** 매일 새벽 4시에 보관 기한이 지난 경로를 정리한다 */
    @Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
    public void deleteExpiredRoutes() {
        routeRetentionService.deleteExpired(LocalDateTime.now());
    }
}
