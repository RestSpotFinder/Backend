package com.restspotfinder.domain.apicount.service;

import com.restspotfinder.domain.apicount.error.ApiCountErrorCode;
import com.restspotfinder.domain.apicount.repository.AddressSearchCountRepository;
import com.restspotfinder.domain.apicount.repository.PlaceSearchCountRepository;
import com.restspotfinder.domain.apicount.repository.RouteSearchCountRepository;
import com.restspotfinder.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * 네이버 API 호출 한도 관리.
 * <p>
 * 카운터는 "한도 미만일 때만 +1" 하는 upsert 한 문장으로 올린다.
 * 항상 별도 트랜잭션(REQUIRES_NEW)으로 즉시 커밋하므로, 호출한 쪽이 외부 API 응답을 기다리는 동안
 * 카운터 행의 잠금을 쥐고 있지 않는다.
 */
@Service
public class ApiCountService {
    private final PlaceSearchCountRepository placeSearchCountRepository;
    private final RouteSearchCountRepository routeSearchCountRepository;
    private final AddressSearchCountRepository addressSearchCountRepository;
    private final long routeMonthlyLimit;
    private final long placeDailyLimit;
    private final long addressDailyLimit;

    public ApiCountService(
            PlaceSearchCountRepository placeSearchCountRepository,
            RouteSearchCountRepository routeSearchCountRepository,
            AddressSearchCountRepository addressSearchCountRepository,
            @Value("${api-limit.route-monthly:60000}") long routeMonthlyLimit,
            @Value("${api-limit.place-daily:25000}") long placeDailyLimit,
            @Value("${api-limit.address-daily:25000}") long addressDailyLimit) {
        this.placeSearchCountRepository = placeSearchCountRepository;
        this.routeSearchCountRepository = routeSearchCountRepository;
        this.addressSearchCountRepository = addressSearchCountRepository;
        this.routeMonthlyLimit = routeMonthlyLimit;
        this.placeDailyLimit = placeDailyLimit;
        this.addressDailyLimit = addressDailyLimit;
    }

    /** 장소 검색: 일일 한도 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void checkPlaceSearchCount(LocalDate today) {
        if (placeSearchCountRepository.increaseIfBelowLimit(today, placeDailyLimit) == 0) {
            throw new BusinessException(ApiCountErrorCode.PLACE_API_CALL_LIMIT_EXCEEDED);
        }
    }

    /** 경로 검색: 월간 한도 (해당 월 1일 행에 누적) */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void checkRouteSearchCount(LocalDate today) {
        if (routeSearchCountRepository.increaseIfBelowLimit(today.withDayOfMonth(1), routeMonthlyLimit) == 0) {
            throw new BusinessException(ApiCountErrorCode.ROUTE_API_CALL_LIMIT_EXCEEDED);
        }
    }

    /** 주소 검색(Geocoding): 일일 한도 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void checkAddressSearchCount(LocalDate today) {
        if (addressSearchCountRepository.increaseIfBelowLimit(today, addressDailyLimit) == 0) {
            throw new BusinessException(ApiCountErrorCode.PLACE_API_CALL_LIMIT_EXCEEDED);
        }
    }
}
