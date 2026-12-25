package com.minton.match.auth.service;

import com.minton.match.member.domain.Member;

/**
 * 로그인 결과.
 *
 * <p>둘 중 하나다. 회원이면 {@link LoggedIn}, 처음 보는 소셜 계정이면 {@link SignupRequired}.
 */
public sealed interface AuthResult {

    record LoggedIn(Member member, Tokens tokens) implements AuthResult {}

    record SignupRequired(String signupToken, long expiresIn) implements AuthResult {}
}
