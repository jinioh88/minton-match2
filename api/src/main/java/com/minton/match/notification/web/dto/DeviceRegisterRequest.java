package com.minton.match.notification.web.dto;

import com.minton.match.notification.domain.Device;
import com.minton.match.notification.domain.DevicePlatform;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 푸시 받을 기기 등록 (S13).
 *
 * @param installationId <b>Firebase 설치 ID</b>다. 등록 토큰이 아니다 (app R11 ①). 앱은 {@code FirebaseMessaging}의
 *     {@code register()}를 부른 뒤 {@code onRegistered}로 받은 값을 보낸다 (app R13 ②)
 * @param appVersion 앱 판. 선택. 어떤 판에서 알림이 안 간다는 신고를 가릴 때 쓰고 화면에는 쓰지 않는다
 */
public record DeviceRegisterRequest(
        @NotBlank(message = "기기 정보를 다시 확인해 주세요")
                @Size(max = Device.MAX_INSTALLATION_ID_LENGTH, message = "기기 정보를 다시 확인해 주세요")
                String installationId,
        @NotNull(message = "기기 정보를 다시 확인해 주세요") DevicePlatform platform,
        @Size(max = 20, message = "앱 판을 다시 확인해 주세요") String appVersion) {}
