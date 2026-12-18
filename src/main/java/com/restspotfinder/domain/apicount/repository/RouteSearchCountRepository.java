package com.restspotfinder.domain.apicount.repository;

import com.restspotfinder.domain.apicount.entity.RouteSearchCount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;

public interface RouteSearchCountRepository extends JpaRepository<RouteSearchCount, LocalDate> {
    /**
     * 해당 월의 호출 횟수를 한도 안에서 1 증가시킨다. 행이 없으면 1 로 만든다.
     * 한 문장으로 처리되므로 조회 후 잠금을 쥐고 있을 필요가 없다.
     *
     * @return 증가했으면 1, 이미 한도에 도달했으면 0
     */
    @Modifying
    @Query(value = """
            INSERT INTO route_search_count (created_at, naver_count) VALUES (:date, 1)
            ON CONFLICT (created_at) DO UPDATE SET naver_count = route_search_count.naver_count + 1
            WHERE route_search_count.naver_count < :limit
            """, nativeQuery = true)
    int increaseIfBelowLimit(@Param("date") LocalDate startOfMonth, @Param("limit") long limit);
}
