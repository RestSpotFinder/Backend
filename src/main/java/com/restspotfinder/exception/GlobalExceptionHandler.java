package com.restspotfinder.exception;

import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;


/**
 * 예외를 공통으로 처리
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * BusinessException 처리
     * 비즈니스 로직에서 발생하는 예외
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusinessException(BusinessException e) {
        String code = e.getErrorCode().getCode();
        String message = e.getErrorCode().getMessage();
        String requestId = MDC.get("requestId");
        ErrorResponse errorResponse = ErrorResponse.of(code, message, requestId);

        return ResponseEntity
                .status(e.getErrorCode().getHttpStatus())
                .body(errorResponse);
    }

    /**
     * 입력값 검증 실패 (@Valid 가 붙은 요청 본문·쿼리 파라미터)
     */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(BindException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(FieldError::getDefaultMessage)
                .orElse(CommonErrorCode.VALIDATION_FAILED.getMessage());

        return badRequest(CommonErrorCode.VALIDATION_FAILED.getCode(), message);
    }

    /**
     * 필수 파라미터 누락, 파라미터 타입 불일치 (예: routeId=abc), 읽을 수 없는 요청 본문
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParameter(MissingServletRequestParameterException e) {
        return badRequest(CommonErrorCode.MISSING_REQUIRED_PARAMETER.getCode(),
                "필수 파라미터(" + e.getParameterName() + ")가 누락되었습니다.");
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ErrorResponse> handleInvalidFormat(Exception e) {
        return badRequest(CommonErrorCode.INVALID_REQUEST_FORMAT.getCode(), CommonErrorCode.INVALID_REQUEST_FORMAT.getMessage());
    }

    /**
     * 컨트롤러 파라미터에 직접 붙인 제약(@NotBlank 등) 위반
     */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleParameterValidation(HandlerMethodValidationException e) {
        String message = e.getAllErrors().stream()
                .findFirst()
                .map(MessageSourceResolvable::getDefaultMessage)
                .orElse(CommonErrorCode.VALIDATION_FAILED.getMessage());

        return badRequest(CommonErrorCode.VALIDATION_FAILED.getCode(), message);
    }

    /**
     * 없는 URL 은 404, 지원하지 않는 HTTP 메서드는 405 로 응답한다 (500 으로 뭉뚱그리지 않는다)
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(NoResourceFoundException e) {
        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.of(CommonErrorCode.RESOURCE_NOT_FOUND.getCode(),
                        CommonErrorCode.RESOURCE_NOT_FOUND.getMessage(), MDC.get("requestId")));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotAllowed(HttpRequestMethodNotSupportedException e) {
        return ResponseEntity
                .status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(ErrorResponse.of(CommonErrorCode.INVALID_REQUEST_FORMAT.getCode(),
                        "지원하지 않는 HTTP 메서드입니다.", MDC.get("requestId")));
    }

    private ResponseEntity<ErrorResponse> badRequest(String code, String message) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(code, message, MDC.get("requestId")));
    }

    /**
     * 예상치 못한 시스템 예외 처리
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpectedException(Exception e) {
        log.error("처리하지 못한 예외", e);

        String code = CommonErrorCode.INTERNAL_SERVER_ERROR.getCode();
        String message = CommonErrorCode.INTERNAL_SERVER_ERROR.getMessage();
        String requestId = MDC.get("requestId");
        ErrorResponse errorResponse = ErrorResponse.of(code, message, requestId);

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(errorResponse);
    }
}