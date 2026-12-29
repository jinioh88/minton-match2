package com.minton.match.common.error;

import org.springframework.http.HttpStatus;

/**
 * 앱과 웹이 분기에 쓰는 오류 코드. 사람이 읽는 문구는 바뀔 수 있으므로 코드로 판단한다.
 *
 * <p>기능별 코드는 해당 패키지에서 이 타입을 구현해 추가한다.
 */
public interface ErrorCode {

    /** 앱과 웹이 보는 코드. 영문 대문자와 밑줄만 쓴다. */
    String code();

    /**
     * 사용자에게 보여줄 한국어 문구. 앱과 웹이 화면에 그대로 쓴다.
     *
     * <p>디자인 시스템의 문구 기준을 따른다: {@code ~해요}체, 이용자를 탓하지 않고 할 수 있는 일을 알려준다. 마침표는 찍지 않는다. 개인정보는 넣지
     * 않는다.
     */
    String message();

    HttpStatus status();
}
