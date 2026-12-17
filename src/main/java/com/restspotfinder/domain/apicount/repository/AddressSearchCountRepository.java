package com.restspotfinder.domain.apicount.repository;

import com.restspotfinder.domain.apicount.entity.AddressSearchCount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;

public interface AddressSearchCountRepository extends JpaRepository<AddressSearchCount, LocalDate> {
    /** @return 증가했으면 1, 이미 한도에 도달했으면 0 */
    @Modifying
    @Query(value = """
            INSERT INTO address_search_count (created_at, naver_count) VALUES (:date, 1)
            ON CONFLICT (created_at) DO UPDATE SET naver_count = address_search_count.naver_count + 1
            WHERE address_search_count.naver_count < :limit
            """, nativeQuery = true)
    int increaseIfBelowLimit(@Param("date") LocalDate today, @Param("limit") long limit);
}
