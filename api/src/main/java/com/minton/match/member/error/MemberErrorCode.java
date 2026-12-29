package com.minton.match.member.error;

import com.minton.match.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 회원과 프로필에서 쓰는 오류 코드. */
public enum MemberErrorCode implements ErrorCode {

    NICKNAME_DUPLICATED("이미 쓰는 닉네임이에요", HttpStatus.CONFLICT),
    PROFILE_ALREADY_COMPLETED("이미 프로필을 입력했어요", HttpStatus.CONFLICT),
    MEMBER_NOT_FOUND("회원을 찾을 수 없어요", HttpStatus.NOT_FOUND),
    AREA_NOT_FOUND("고를 수 없는 동네예요", HttpStatus.BAD_REQUEST),
    OPTIONAL_INFO_CONSENT_REQUIRED("선택 정보를 적으려면 안내에 동의해야 해요", HttpStatus.BAD_REQUEST);

    private final String message;
    private final HttpStatus status;

    MemberErrorCode(String message, HttpStatus status) {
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
