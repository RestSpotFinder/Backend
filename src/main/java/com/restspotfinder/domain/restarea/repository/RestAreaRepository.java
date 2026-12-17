package com.restspotfinder.domain.restarea.repository;

import com.restspotfinder.domain.restarea.entity.RestArea;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RestAreaRepository extends JpaRepository<RestArea, Long> {
    List<RestArea> findByRouteName(String routeName);

    @Query("SELECT r FROM RestArea r LEFT JOIN FETCH r.fuelStation WHERE r.restAreaId = :restAreaId")
    Optional<RestArea> findByIdWithFuelStation(@Param("restAreaId") Long restAreaId);
}
