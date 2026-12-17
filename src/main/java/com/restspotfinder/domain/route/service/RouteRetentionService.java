package com.restspotfinder.domain.route.service;

import com.restspotfinder.domain.route.repository.RouteRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 오래된 경로 정리.
 * <p>
 * 검색할 때마다 옵션별 전체 경로 좌표가 저장되어 route 테이블이 계속 커진다 (2년 동안 약 3만 건, 1.3GB).
 * route.retention-days 를 설정하면 그보다 오래된 경로를 지운다. 기본값 0 은 "지우지 않음" 이다.
 */
@Slf4j
@Service
public class RouteRetentionService {
    private final RouteRepository routeRepository;
    private final int retentionDays;

    public RouteRetentionService(RouteRepository routeRepository,
                                 @Value("${route.retention-days:0}") int retentionDays) {
        this.routeRepository = routeRepository;
        this.retentionDays = retentionDays;
    }

    /** @return 삭제한 경로 수 */
    @Transactional
    public int deleteExpired(LocalDateTime now) {
        if (retentionDays <= 0) {
            return 0;
        }
        int deleted = routeRepository.deleteCreatedBefore(now.minusDays(retentionDays));
        log.info("보관 기한({}일)이 지난 경로 {}건 삭제", retentionDays, deleted);
        return deleted;
    }
}
