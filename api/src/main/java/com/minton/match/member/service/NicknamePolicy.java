package com.minton.match.member.service;

import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * 닉네임 규칙 (D9).
 *
 * <p>2~12자, 한글·영문·숫자만. 공백과 특수문자는 쓸 수 없다. 금지어 차단은 S29에서 붙인다.
 */
@Component
public class NicknamePolicy {

    public static final int MIN_LENGTH = 2;
    public static final int MAX_LENGTH = 12;

    /** 완성형 한글, 자음·모음 단독, 영문, 숫자만 허용한다. */
    private static final Pattern ALLOWED = Pattern.compile("^[가-힣ㄱ-ㅎㅏ-ㅣa-zA-Z0-9]+$");

    public boolean isValid(String nickname) {
        if (nickname == null) {
            return false;
        }
        int length = nickname.codePointCount(0, nickname.length());
        return length >= MIN_LENGTH && length <= MAX_LENGTH && ALLOWED.matcher(nickname).matches();
    }
}
