package com.minton.match.common.error;

import org.springframework.http.HttpStatus;

/** 어느 기능에서나 쓰는 오류 코드. */
public enum CommonErrorCode implements ErrorCode {

    INVALID_REQUEST("요청 값이 올바르지 않습니다.", HttpStatus.BAD_REQUEST),
    NOT_FOUND("요청한 정보를 찾을 수 없습니다.", HttpStatus.NOT_FOUND),
    METHOD_NOT_ALLOWED("지원하지 않는 요청 방식입니다.", HttpStatus.METHOD_NOT_ALLOWED),
    INTERNAL_ERROR("잠시 후 다시 시도해 주세요.", HttpStatus.INTERNAL_SERVER_ERROR);

    private final String message;
    private final HttpStatus status;

    CommonErrorCode(String message, HttpStatus status) {
        this.message = message;
        this.status = status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }
}
