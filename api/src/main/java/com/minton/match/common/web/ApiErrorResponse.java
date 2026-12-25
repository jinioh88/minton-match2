package com.minton.match.common.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * 오류 응답 형식. 앱과 웹은 {@code code}로 분기하고 {@code message}를 보여준다.
 *
 * <p>이 형식은 API 명세(shared/api-spec)와 같아야 한다.
 *
 * @param code 오류 코드
 * @param message 사용자에게 보여줄 문구
 * @param fields 입력 값이 잘못된 항목. 없으면 응답에 넣지 않는다
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ApiErrorResponse(String code, String message, List<FieldError> fields) {

    public ApiErrorResponse(String code, String message) {
        this(code, message, List.of());
    }

    /**
     * @param field 잘못된 항목 이름
     * @param message 무엇이 잘못됐는지
     */
    public record FieldError(String field, String message) {}
}
