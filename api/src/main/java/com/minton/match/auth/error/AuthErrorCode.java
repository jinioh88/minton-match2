package com.minton.match.auth.error;

import com.minton.match.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 로그인과 가입에서 쓰는 오류 코드. */
public enum AuthErrorCode implements ErrorCode {

    INVALID_SOCIAL_TOKEN("로그인에 실패했습니다. 다시 시도해 주세요.", HttpStatus.UNAUTHORIZED),
    PROVIDER_NOT_SUPPORTED("아직 지원하지 않는 로그인 수단입니다.", HttpStatus.BAD_REQUEST),
    SIGNUP_TOKEN_INVALID("가입 시간이 지났습니다. 처음부터 다시 진행해 주세요.", HttpStatus.UNAUTHORIZED),
    ALREADY_SIGNED_UP("이미 가입된 계정입니다. 다시 로그인해 주세요.", HttpStatus.CONFLICT),
    AGE_NOT_CONFIRMED("만 14세 이상만 가입할 수 있습니다.", HttpStatus.BAD_REQUEST),
    TERMS_NOT_AGREED("필수 약관에 모두 동의해야 합니다.", HttpStatus.BAD_REQUEST),
    REFRESH_TOKEN_INVALID("다시 로그인해 주세요.", HttpStatus.UNAUTHORIZED),
    UNAUTHORIZED("로그인이 필요합니다.", HttpStatus.UNAUTHORIZED),
    PROFILE_REQUIRED("프로필을 입력해야 이용할 수 있습니다.", HttpStatus.FORBIDDEN);

    private final String message;
    private final HttpStatus status;

    AuthErrorCode(String message, HttpStatus status) {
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
