package com.restspotfinder.domain.apicount.repository;

import com.restspotfinder.domain.apicount.entity.PlaceSearchCount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;

public interface PlaceSearchCountRepository extends JpaRepository<PlaceSearchCount, LocalDate> {
    /** @return 증가했으면 1, 이미 한도에 도달했으면 0 */
    @Modifying
    @Query(value = """
            INSERT INTO place_search_count (created_at, naver_count) VALUES (:date, 1)
            ON CONFLICT (created_at) DO UPDATE SET naver_count = place_search_count.naver_count + 1
            WHERE place_search_count.naver_count < :limit
            """, nativeQuery = true)
    int increaseIfBelowLimit(@Param("date") LocalDate today, @Param("limit") long limit);
}
