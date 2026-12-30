package com.minton.match.common.error;

import org.springframework.http.HttpStatus;

/** 어느 기능에서나 쓰는 오류 코드. */
public enum CommonErrorCode implements ErrorCode {

    INVALID_REQUEST("입력한 내용을 다시 확인해 주세요", HttpStatus.BAD_REQUEST),
    /** 고를 수 없는 동네. 프로필의 선호 동네와 모집 글의 장소가 함께 쓴다. */
    AREA_NOT_FOUND("고를 수 없는 동네예요", HttpStatus.BAD_REQUEST),
    NOT_FOUND("찾을 수 없는 정보예요", HttpStatus.NOT_FOUND),
    METHOD_NOT_ALLOWED("지원하지 않는 요청이에요", HttpStatus.METHOD_NOT_ALLOWED),
    UNSUPPORTED_MEDIA_TYPE("보낸 형식을 읽을 수 없어요", HttpStatus.UNSUPPORTED_MEDIA_TYPE),
    INTERNAL_ERROR("잠시 후 다시 시도해 주세요", HttpStatus.INTERNAL_SERVER_ERROR),
    /** 잠깐 몰려서 처리하지 못했다. 다시 보내면 된다. */
    SERVICE_BUSY("잠시 후 다시 시도해 주세요", HttpStatus.SERVICE_UNAVAILABLE);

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
