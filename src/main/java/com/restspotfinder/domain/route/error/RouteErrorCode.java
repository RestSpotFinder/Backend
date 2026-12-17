package com.restspotfinder.domain.route.error;

import com.restspotfinder.exception.ErrorCode;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
@AllArgsConstructor
public enum RouteErrorCode implements ErrorCode {
    NOT_FOUND("ROUTE_NOT_FOUND", "해당 경로를 찾을 수 없습니다.", HttpStatus.NOT_FOUND),
    INVALID_ROUTE_LIST("ROUTE_INVALID_LIST", "routeList는 비어 있을 수 없습니다.", HttpStatus.BAD_REQUEST),
    ROUTE_EXPIRED("ROUTE_EXPIRED", "저장된 경로가 없습니다. 다시 검색해 주세요.", HttpStatus.NOT_FOUND),
    ROUTE_UNAVAILABLE("ROUTE_UNAVAILABLE", "해당 출발지와 도착지로는 경로를 찾을 수 없습니다.", HttpStatus.UNPROCESSABLE_CONTENT),
    EXTERNAL_API_ERROR("ROUTE_EXTERNAL_API_ERROR", "경로 탐색 서비스 호출 중 오류가 발생했습니다.", HttpStatus.BAD_GATEWAY);

    private final String code;
    private final String message;
    private final HttpStatus httpStatus;
} 