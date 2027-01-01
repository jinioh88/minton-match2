package com.minton.match.meetup.web.dto;

import com.minton.match.meetup.domain.Application;
import jakarta.validation.constraints.Size;

/**
 * 신청하기 (S07, A07).
 *
 * <p>구간은 보내지 않는다. 서버가 내 급수로 정한다 (D36).
 *
 * @param message 주최자에게 남기는 한마디 (C1). 선택이다. 앞뒤 공백은 턴다
 */
public record ApplicationCreateRequest(
        @Size(max = Application.MAX_MESSAGE_LENGTH, message = "한마디는 200자까지 적을 수 있어요") String message) {

    public ApplicationCreateRequest {
        message = blankToNull(message);
    }

    private static String blankToNull(String text) {
        if (text == null) {
            return null;
        }
        String stripped = text.strip();
        return stripped.isEmpty() ? null : stripped;
    }
}
