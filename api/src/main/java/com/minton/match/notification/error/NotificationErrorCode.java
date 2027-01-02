package com.minton.match.notification.error;

import com.minton.match.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 알림과 기기에서 쓰는 오류 코드 (S13, S14). */
public enum NotificationErrorCode implements ErrorCode {

    /**
     * 로그아웃한 회원의 접근 토큰으로 기기를 등록하려 했다 (app R11 ③, R13 ①).
     *
     * <p>접근 토큰은 로그아웃 뒤에도 최대 30분 살아 있다. 그사이 다시 등록되면 로그아웃했는데 알림이 계속 오므로,
     * <b>마지막 로그아웃보다 먼저 발급된 토큰</b>은 받지 않는다. 앱은 다시 로그인한 뒤에 등록한다.
     */
    LOGGED_OUT("다시 로그인한 뒤에 알림을 켜 주세요", HttpStatus.UNAUTHORIZED);

    private final String message;
    private final HttpStatus status;

    NotificationErrorCode(String message, HttpStatus status) {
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
