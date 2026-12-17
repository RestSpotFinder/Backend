package com.restspotfinder.sleeparea;

import com.restspotfinder.domain.sleeparea.domain.SleepArea;
import com.restspotfinder.domain.sleeparea.repository.SleepAreaRepository;
import com.restspotfinder.support.PostgisTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 운영 DB 에 실행할 졸음쉼터 적재 스크립트가 엔티티 스키마와 맞는지 확인한다.
 */
class SleepAreaMigrationTest extends PostgisTestSupport {
    private static final String MIGRATION = "db/migration/V20261217_2__sleep_area.sql";

    @Autowired
    private DataSource dataSource;
    @Autowired
    private SleepAreaRepository sleepAreaRepository;

    @BeforeEach
    void clear() {
        sleepAreaRepository.deleteAll();
    }

    @Test
    @DisplayName("스크립트를 실행하면 231곳이 적재되고 그중 188곳이 조회 대상이다")
    void loadsAll() {
        runMigration();

        List<SleepArea> all = sleepAreaRepository.findAll();
        List<SleepArea> confirmed = sleepAreaRepository.findByDirectionConfirmedTrue();

        assertThat(all).hasSize(231);
        assertThat(confirmed).hasSize(188);
        assertThat(confirmed).allSatisfy(sleepArea -> {
            assertThat(sleepArea.getAccessBearing()).isBetween(0, 359);
            assertThat(sleepArea.getLatitude()).isBetween(33.0, 39.0);
            assertThat(sleepArea.getLongitude()).isBetween(124.0, 132.0);
            assertThat(sleepArea.getSleepAreaName()).isNotBlank();
        });
    }

    @Test
    @DisplayName("스크립트를 두 번 실행해도 중복 적재되지 않는다")
    void idempotent() {
        runMigration();
        runMigration();

        assertThat(sleepAreaRepository.count()).isEqualTo(231);
    }

    private void runMigration() {
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator(new FileSystemResource(MIGRATION));
        // DO $$ ... $$ 블록 안의 세미콜론에서 문장이 잘리지 않도록 파일 전체를 한 문장으로 실행한다
        populator.setSeparator("^^^ END OF SCRIPT ^^^");
        populator.execute(dataSource);
    }
}
