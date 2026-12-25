package com.minton.match.common.error;

/**
 * 규칙에 어긋나 처리할 수 없을 때 던진다. 예: 자리가 찼다, 급수가 맞지 않는다.
 *
 * <p>예외 메시지에 개인정보를 넣지 않는다. 로그에 남는다.
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.code());
        this.errorCode = errorCode;
    }

    public BusinessException(ErrorCode errorCode, String detailForLog) {
        super(errorCode.code() + ": " + detailForLog);
        this.errorCode = errorCode;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }
}
