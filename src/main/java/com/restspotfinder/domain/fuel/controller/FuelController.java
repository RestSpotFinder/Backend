package com.restspotfinder.domain.fuel.controller;

import com.restspotfinder.domain.fuel.entity.FuelStation;
import com.restspotfinder.domain.fuel.error.FuelErrorCode;
import com.restspotfinder.domain.fuel.service.FuelService;
import com.restspotfinder.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

@RestController
public class FuelController {
    static final String ADMIN_TOKEN_HEADER = "X-Admin-Token";

    private final FuelService fuelService;
    private final String adminToken;

    public FuelController(FuelService fuelService, @Value("${fuel.admin-token:}") String adminToken) {
        this.fuelService = fuelService;
        this.adminToken = adminToken;
    }

    @GetMapping("/api/fuel")
    public ResponseEntity<?> getAll() {
        List<FuelStation> responses = fuelService.getAll();

        return ResponseEntity.ok(responses);
    }

    /**
     * 스케줄러를 기다리지 않고 바로 갱신한다. 누구나 외부 API 호출을 일으키지 못하도록
     * 설정값 fuel.admin-token 과 같은 X-Admin-Token 헤더가 있어야 한다. 설정이 비어 있으면 늘 거절한다.
     */
    @PutMapping("/api/fuel")
    public ResponseEntity<?> updateFuelStations(@RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String token) {
        if (!isAdmin(token)) {
            throw new BusinessException(FuelErrorCode.FORBIDDEN);
        }
        fuelService.updateFuelStationsFromApi();

        return ResponseEntity.ok().build();
    }

    private boolean isAdmin(String token) {
        if (adminToken.isBlank() || token == null) {
            return false;
        }
        // 길이·내용에 따라 비교 시간이 달라지지 않도록 상수 시간 비교를 쓴다
        return MessageDigest.isEqual(adminToken.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8));
    }
}
