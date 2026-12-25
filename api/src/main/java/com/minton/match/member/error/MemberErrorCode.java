package com.minton.match.member.error;

import com.minton.match.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 회원과 프로필에서 쓰는 오류 코드. */
public enum MemberErrorCode implements ErrorCode {

    NICKNAME_DUPLICATED("이미 쓰고 있는 닉네임입니다.", HttpStatus.CONFLICT),
    PROFILE_ALREADY_COMPLETED("이미 프로필을 입력했습니다.", HttpStatus.CONFLICT),
    MEMBER_NOT_FOUND("회원을 찾을 수 없습니다.", HttpStatus.NOT_FOUND),
    AREA_NOT_FOUND("고를 수 없는 동네입니다.", HttpStatus.BAD_REQUEST);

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
