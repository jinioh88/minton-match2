package com.minton.match.auth.domain;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * 가입할 때 동의받는 약관.
 *
 * <p>개인정보 처리방침은 동의받지 않고 링크로 안내만 한다(L3, 2026-12-29). 그래서 여기에 두지 않는다. 동의가 필요한 문서가 생기면 값을 더하고 {@link
 * #REQUIRED}에 넣을지 함께 정한다.
 *
 * <p>서버는 동의한 문서의 종류와 시행일, 시각만 남긴다. 문서 본문은 웹(W07)에 둔다.
 */
public enum TermsType {
    /** 이용약관. 가입에 반드시 필요하다. */
    TERMS_OF_SERVICE,

    /**
     * 선택 정보(구력, 레슨 기간, 소개)를 적는 데 대한 동의(L10).
     *
     * <p>가입 조건이 아니다. 프로필에 선택 정보를 넣을 때 받는다. 판은 동의 화면에 보여준 안내문의 시행일이다.
     */
    OPTIONAL_PROFILE_INFO;

    /**
     * 가입에 반드시 필요한 약관.
     *
     * <p>값을 더할 때 자동으로 필수가 되지 않도록, 전체가 아니라 필요한 것만 적는다.
     */
    public static final Set<TermsType> REQUIRED = Collections.unmodifiableSet(EnumSet.of(TERMS_OF_SERVICE));

    /**
     * 가입 요청으로 받을 수 있는 종류.
     *
     * <p>선택 정보 동의는 이용약관 동의와 묶지 않는다(L3, L10). 가입 단계에서는 프로필이 아직 없어 받을 자리도 없다.
     */
    public static final Set<TermsType> SIGNUP_ALLOWED =
            Collections.unmodifiableSet(EnumSet.of(TERMS_OF_SERVICE));
}
