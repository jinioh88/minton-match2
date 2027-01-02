package com.minton.match.common.web;

import com.minton.match.common.error.BusinessException;
import com.minton.match.common.error.CommonErrorCode;
import com.minton.match.common.error.ErrorCode;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** 모든 오류를 {@link ApiErrorResponse} 형식으로 바꾼다. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiErrorResponse> handleBusiness(BusinessException e) {
        log.info("규칙 위반: {}", e.getMessage());
        ErrorCode errorCode = e.errorCode();
        return ResponseEntity.status(errorCode.status())
                .body(new ApiErrorResponse(errorCode.code(), e.userMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(MethodArgumentNotValidException e) {
        List<ApiErrorResponse.FieldError> fields = e.getBindingResult().getFieldErrors().stream()
                .map(error -> new ApiErrorResponse.FieldError(error.getField(), error.getDefaultMessage()))
                .toList();
        ErrorCode errorCode = CommonErrorCode.INVALID_REQUEST;
        return ResponseEntity.status(errorCode.status())
                .body(new ApiErrorResponse(errorCode.code(), errorCode.message(), fields));
    }

    /** 본문이 JSON이 아니거나 타입이 맞지 않을 때. 자세한 내용은 로그에만 남긴다. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableBody(HttpMessageNotReadableException e) {
        log.info("본문을 읽지 못함: {}", e.getMessage());
        return toResponse(CommonErrorCode.INVALID_REQUEST);
    }

    /** 쿼리 파라미터가 빠졌을 때. */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingParameter(MissingServletRequestParameterException e) {
        ErrorCode errorCode = CommonErrorCode.INVALID_REQUEST;
        return ResponseEntity.status(errorCode.status())
                .body(new ApiErrorResponse(
                        errorCode.code(),
                        errorCode.message(),
                        List.of(new ApiErrorResponse.FieldError(e.getParameterName(), "꼭 보내야 해요"))));
    }

    /**
     * 쿼리 파라미터나 주소의 값을 타입으로 바꾸지 못했을 때.
     *
     * <p>예: {@code dateFrom=2026-13-01}, {@code skillLevels=Z}, {@code /meetups/abc}. 이용자가 보낸 값이
     * 잘못된 것이므로 서버 오류가 아니라 `400`이다.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        log.info("값을 읽지 못함: {}={}", e.getName(), e.getValue());
        ErrorCode errorCode = CommonErrorCode.INVALID_REQUEST;
        return ResponseEntity.status(errorCode.status())
                .body(new ApiErrorResponse(
                        errorCode.code(),
                        errorCode.message(),
                        List.of(new ApiErrorResponse.FieldError(e.getName(), "값을 다시 확인해 주세요"))));
    }

    /** 쿼리 파라미터 값이 규칙에 맞지 않을 때. */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleParameterViolation(ConstraintViolationException e) {
        List<ApiErrorResponse.FieldError> fields = e.getConstraintViolations().stream()
                .map(violation -> new ApiErrorResponse.FieldError(
                        lastNode(violation.getPropertyPath().toString()), violation.getMessage()))
                .toList();
        ErrorCode errorCode = CommonErrorCode.INVALID_REQUEST;
        return ResponseEntity.status(errorCode.status())
                .body(new ApiErrorResponse(errorCode.code(), errorCode.message(), fields));
    }

    /** JSON이 아닌 본문을 보냈을 때. */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException e) {
        return toResponse(CommonErrorCode.UNSUPPORTED_MEDIA_TYPE);
    }

    @ExceptionHandler({NoResourceFoundException.class})
    public ResponseEntity<ApiErrorResponse> handleNotFound(Exception e) {
        return toResponse(CommonErrorCode.NOT_FOUND);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodNotAllowed(HttpRequestMethodNotSupportedException e) {
        return toResponse(CommonErrorCode.METHOD_NOT_ALLOWED);
    }

    /** 예상하지 못한 오류. 자세한 내용은 응답에 넣지 않고 로그에만 남긴다. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception e) {
        log.error("처리하지 못한 오류", e);
        return toResponse(CommonErrorCode.INTERNAL_ERROR);
    }

    private static String lastNode(String propertyPath) {
        int lastDot = propertyPath.lastIndexOf('.');
        return lastDot < 0 ? propertyPath : propertyPath.substring(lastDot + 1);
    }

    private ResponseEntity<ApiErrorResponse> toResponse(ErrorCode errorCode) {
        return ResponseEntity.status(errorCode.status())
                .body(new ApiErrorResponse(errorCode.code(), errorCode.message()));
    }
}
