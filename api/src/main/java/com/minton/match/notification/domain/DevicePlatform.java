package com.minton.match.notification.domain;

/**
 * 기기의 운영체제 (S13).
 *
 * <p>보내는 형식을 가르는 데 쓴다 — Android는 알림 채널을, iPhone은 APNs 설정을 함께 보낸다.
 *
 * <p>iPhone은 Firebase에 APNs 인증 키를 올려야 실제로 도착하고 그 키에는 유료 가입이 필요하다(app R12 ①).
 * 이번 주에는 Android에서만 확인하지만 <b>서버와 명세는 두 운영체제를 모두 담는다.</b>
 */
public enum DevicePlatform {
    ANDROID,
    IOS
}
