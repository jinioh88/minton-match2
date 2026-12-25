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

    /** 사용자에게 보여줄 한국어 문구. 개인정보를 넣지 않는다. */
    String message();

    HttpStatus status();
}
