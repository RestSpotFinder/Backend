package com.restspotfinder.domain.sleeparea.controller;

import com.restspotfinder.domain.sleeparea.dto.SleepAreaResponse;
import com.restspotfinder.domain.sleeparea.service.SleepAreaService;
import com.restspotfinder.exception.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "졸음쉼터[SleepArea] API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/sleeparea")
public class SleepAreaController {
    private final SleepAreaService sleepAreaService;

    @Operation(summary = "경로별 접근 가능 졸음쉼터 API",
            description = "routeId 경로에서 진입할 수 있는 졸음쉼터를 진행 순서대로 반환한다. " +
                    "<br> 공공데이터의 방향 표기와 좌표가 서로 맞지 않는 곳은 결과에서 제외된다.")
    @ApiResponse(responseCode = "200", content = {@Content(array = @ArraySchema(schema = @Schema(implementation = SleepAreaResponse.class)))})
    @ApiResponse(responseCode = "404", description = "경로 없음", content = {@Content(schema = @Schema(implementation = ErrorResponse.class))})
    @GetMapping("/route")
    public ResponseEntity<List<SleepAreaResponse>> getSleepAreasOnRoute(@RequestParam long routeId) {
        return ResponseEntity.ok(sleepAreaService.getSleepAreasOnRoute(routeId));
    }
}
