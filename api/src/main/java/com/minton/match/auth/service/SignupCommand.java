package com.minton.match.auth.service;

import com.minton.match.auth.domain.TermsType;
import java.util.Map;

/**
 * 가입 요청.
 *
 * @param signupToken 소셜 로그인에서 받은 가입 토큰
 * @param ageConfirmed 만 14세 이상임을 본인이 확인했는지(P5)
 * @param agreedTerms 동의한 약관과 그 판
 */
public record SignupCommand(String signupToken, boolean ageConfirmed, Map<TermsType, String> agreedTerms) {}
