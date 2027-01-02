package com.minton.match.notification.service.push;

/**
 * 설치 ID 하나에 보낸 결과.
 *
 * @param unregistered 그 설치 ID가 더는 쓰이지 않는다(FCM의 {@code UNREGISTERED}). <b>이때만 기기를 지운다</b>
 * @param deviceId 기록할 기기 번호. 발송기는 모르고 부르는 쪽이 {@link #withDeviceId}로 붙인다
 */
public record PushSendOutcome(
        String installationId, boolean sent, boolean unregistered, String error, Long deviceId) {

    public static PushSendOutcome sent(String installationId) {
        return new PushSendOutcome(installationId, true, false, null, null);
    }

    /**
     * 기기 번호를 붙인다.
     *
     * <p>발송기는 설치 ID만 안다. 기록은 번호로 해야 하므로, 보낸 뒤 부르는 쪽이 붙여 준다. 번호로 기록하면
     * 기기 행이 지워져도(로그아웃, {@code UNREGISTERED}) 기록이 망가지지 않는다.
     */
    public PushSendOutcome withDeviceId(Long deviceId) {
        return new PushSendOutcome(installationId, sent, unregistered, error, deviceId);
    }

    /**
     * 그 설치 ID가 끝났다. 기기 행을 지운다.
     *
     * <p><b>보낸 내용이 잘못됐을 때는 이것을 쓰지 않는다.</b> FCM은 내용이 잘못돼도 {@code INVALID_ARGUMENT}로
     * 답하는데, 그것까지 여기로 묶으면 <b>우리 쪽 실수 하나로 모두의 기기가 지워진다</b>
     * ([토큰 관리 문서](https://firebase.google.com/docs/cloud-messaging/manage-tokens),
     * 2027-01-01에 공통 세션이 짚음).
     */
    public static PushSendOutcome unregistered(String installationId) {
        return new PushSendOutcome(installationId, false, true, "UNREGISTERED", null);
    }

    public static PushSendOutcome failed(String installationId, String error) {
        return new PushSendOutcome(installationId, false, false, error, null);
    }
}
