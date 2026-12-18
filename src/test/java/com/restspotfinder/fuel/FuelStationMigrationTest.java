package com.restspotfinder.fuel;

import com.restspotfinder.domain.fuel.entity.FuelStation;
import com.restspotfinder.domain.fuel.entity.FuelUpdateHistory;
import com.restspotfinder.domain.fuel.repository.FuelStationRepository;
import com.restspotfinder.domain.fuel.repository.FuelUpdateHistoryRepository;
import com.restspotfinder.support.PostgisTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 운영 DB 에 실행할 fuel_station.updated_at 추가 스크립트를 확인한다.
 */
class FuelStationMigrationTest extends PostgisTestSupport {
    private static final String MIGRATION = "db/migration/V20261218_2__fuel_station_updated_at.sql";
    private static final LocalDateTime LAST_SUCCESS = LocalDateTime.of(2026, 3, 5, 9, 0, 1);

    @Autowired
    private DataSource dataSource;
    @Autowired
    private FuelStationRepository fuelStationRepository;
    @Autowired
    private FuelUpdateHistoryRepository fuelUpdateHistoryRepository;

    @BeforeEach
    void setUp() {
        fuelStationRepository.deleteAll();
        fuelUpdateHistoryRepository.deleteAll();
        fuelUpdateHistoryRepository.saveAll(List.of(
                FuelUpdateHistory.success(226, LAST_SUCCESS.minusDays(1)),
                FuelUpdateHistory.success(226, LAST_SUCCESS),
                FuelUpdateHistory.failure(LAST_SUCCESS.plusDays(1))));
        fuelStationRepository.saveAll(List.of(station("B00170"), station("B00171")));
    }

    @Test
    @DisplayName("기존 행은 마지막 성공 갱신 시각으로 채우고, API 에서 사라진 주유소는 비워 둔다")
    void backfill() {
        runMigration();

        assertThat(fuelStationRepository.findById("B00170").orElseThrow().getUpdatedAt()).isEqualTo(LAST_SUCCESS);
        assertThat(fuelStationRepository.findById("B00171").orElseThrow().getUpdatedAt()).isNull();
    }

    @Test
    @DisplayName("두 번 실행해도 이미 찍힌 갱신 시각을 덮어쓰지 않는다")
    void idempotent() {
        runMigration();
        FuelStation updated = fuelStationRepository.findById("B00170").orElseThrow();
        updated.markUpdated(LAST_SUCCESS.plusDays(10));
        fuelStationRepository.save(updated);

        runMigration();

        assertThat(fuelStationRepository.findById("B00170").orElseThrow().getUpdatedAt()).isEqualTo(LAST_SUCCESS.plusDays(10));
    }

    private void runMigration() {
        new ResourceDatabasePopulator(new FileSystemResource(MIGRATION)).execute(dataSource);
    }

    private static FuelStation station(String code) {
        return FuelStation.builder().serviceAreaCode(code).serviceAreaName(code).gasolinePrice("1,700원").build();
    }
}
