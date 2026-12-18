package com.restspotfinder.domain.fuel.service;

import com.restspotfinder.domain.fuel.entity.FuelStation;
import com.restspotfinder.domain.fuel.entity.FuelUpdateHistory;
import com.restspotfinder.domain.fuel.error.FuelErrorCode;
import com.restspotfinder.domain.fuel.repository.FuelStationRepository;
import com.restspotfinder.domain.fuel.repository.FuelUpdateHistoryRepository;
import com.restspotfinder.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class FuelService {
    private final FuelStationRepository fuelStationRepository;
    private final FuelUpdateHistoryRepository fuelUpdateHistoryRepository;
    private final FuelApiClient fuelApiClient;

    public List<FuelStation> getAll() {
        return fuelStationRepository.findAll();
    }

    /**
     * 도로공사 API 의 주유소 가격을 받아 저장하고 결과를 이력으로 남긴다.
     * <p>
     * 메서드 전체를 트랜잭션으로 묶지 않는다. 묶으면 실패 이력을 저장한 뒤 예외를 던질 때 이력까지 롤백된다.
     * 가격 저장(saveAll)과 이력 저장은 각각 자기 트랜잭션에서 커밋된다.
     * <p>
     * 이번 응답에 들어 있던 주유소에만 갱신 시각을 찍는다. 응답에서 빠진 주유소는 시각이 멈춰
     * {@link FuelStation#STALE_AFTER} 가 지나면 상세 화면에서 가격이 빠진다.
     */
    public void updateFuelStationsFromApi() {
        LocalDateTime startedAt = LocalDateTime.now();

        List<FuelStation> fetchedList;
        try {
            fetchedList = fuelApiClient.fetchAll();
        } catch (RuntimeException e) {
            throw fail(startedAt, FuelErrorCode.UPDATE_FAILED, e);
        }
        if (fetchedList == null || fetchedList.isEmpty()) {
            throw fail(startedAt, FuelErrorCode.API_DATA_EMPTY, null);
        }

        fetchedList.forEach(station -> station.markUpdated(startedAt));
        int savedCount;
        try {
            savedCount = fuelStationRepository.saveAll(fetchedList).size();
        } catch (RuntimeException e) {
            throw fail(startedAt, FuelErrorCode.UPDATE_FAILED, e);
        }

        fuelUpdateHistoryRepository.save(FuelUpdateHistory.success(savedCount, startedAt));
        log.info("주유소 가격 데이터 업데이트 완료 - 업데이트된 데이터: {}건", savedCount);
    }

    private BusinessException fail(LocalDateTime startedAt, FuelErrorCode errorCode, Exception cause) {
        fuelUpdateHistoryRepository.save(FuelUpdateHistory.failure(startedAt));
        if (cause == null) {
            log.error("주유소 가격 데이터 업데이트 실패: {}", errorCode.getMessage());
            return new BusinessException(errorCode);
        }
        log.error("주유소 가격 데이터 업데이트 실패: {}", cause.getMessage());
        return new BusinessException(errorCode, cause);
    }
}
