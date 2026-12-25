package com.minton.match.auth.domain;

/**
 * 가입할 때 동의해야 하는 약관(D8).
 *
 * <p>서버는 종류와 판, 동의 시각만 남긴다. 문서 본문은 웹(W07)에 둔다.
 */
public enum TermsType {
    TERMS_OF_SERVICE,
    PRIVACY_POLICY;

    /** 가입에 반드시 필요한 약관. */
    public static final java.util.Set<TermsType> REQUIRED =
            java.util.Collections.unmodifiableSet(java.util.EnumSet.allOf(TermsType.class));
}
