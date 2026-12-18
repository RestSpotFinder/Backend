package com.restspotfinder.domain.sleeparea.repository;

import com.restspotfinder.domain.sleeparea.domain.SleepArea;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SleepAreaRepository extends JpaRepository<SleepArea, Long> {
    /** 방향이 확인된 졸음쉼터만 조회한다 */
    List<SleepArea> findByDirectionConfirmedTrue();
}
