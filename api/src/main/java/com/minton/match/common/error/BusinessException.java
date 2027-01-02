package com.minton.match.common.error;

/**
 * 규칙에 어긋나 처리할 수 없을 때 던진다. 예: 자리가 찼다, 급수가 맞지 않는다.
 *
 * <p>예외 메시지에 개인정보를 넣지 않는다. 로그에 남는다.
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    /** 화면에 보여줄 문구. {@code null}이면 {@link ErrorCode#message()}를 쓴다. */
    private final String userMessage;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.code());
        this.errorCode = errorCode;
        this.userMessage = null;
    }

    public BusinessException(ErrorCode errorCode, String detailForLog) {
        super(errorCode.code() + ": " + detailForLog);
        this.errorCode = errorCode;
        this.userMessage = null;
    }

    /**
     * 화면 문구에 <b>실제 값</b>을 채워 넣어야 할 때 쓴다.
     *
     * <p>예: 글을 고치다 막혔을 때 `참가자 가운데 C 급수가 있어 이 구간을 뺄 수 없어요`처럼 급수와 인원을 넣어 보낸다(app R10 ⑤).
     * 코드에 고정 문구만 두면 "조건에 맞지 않아요"밖에 말할 수 없어, 주최자가 어느 구간을 어떻게 고쳐야 할지 알 수 없다.
     *
     * <p>문구에는 <b>개인을 알 수 있는 값을 넣지 않는다.</b> 급수와 인원까지만 넣고 닉네임은 넣지 않는다.
     */
    public static BusinessException withMessage(ErrorCode errorCode, String userMessage, String detailForLog) {
        return new BusinessException(errorCode, userMessage, detailForLog);
    }

    private BusinessException(ErrorCode errorCode, String userMessage, String detailForLog) {
        super(errorCode.code() + ": " + detailForLog);
        this.errorCode = errorCode;
        this.userMessage = userMessage;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    /** 화면에 보여줄 문구. 따로 정하지 않았으면 코드에 적힌 문구다. */
    public String userMessage() {
        return userMessage == null ? errorCode.message() : userMessage;
    }
}
