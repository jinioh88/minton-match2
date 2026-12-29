package com.minton.match.member.web.dto;

/**
 * 프로필을 입력해 가입을 끝냈을 때의 응답.
 *
 * <p>접근 토큰에 회원 상태가 들어 있어, 가입 전에 받은 토큰은 프로필을 끝낸 뒤에도 {@code PROFILE_REQUIRED}로 남는다. 그대로 두면 앱이 최대 토큰
 * 수명만큼 제한된 권한으로 움직이므로 여기서 새 접근 토큰을 함께 준다.
 *
 * <p>갱신 토큰은 다시 주지 않는다. 갱신 토큰에는 상태가 들어 있지 않고, 재발급할 때 그 시점의 상태를 다시 읽기 때문이다.
 *
 * @param profile 입력된 프로필
 * @param accessToken 새 접근 토큰. 앱은 가지고 있던 접근 토큰을 이것으로 바꾼다
 * @param accessTokenExpiresIn 남은 시간(초)
 */
public record SignupCompletedResponse(
        MyProfileResponse profile, String accessToken, long accessTokenExpiresIn) {}
