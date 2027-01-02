package com.minton.match.notification.web.dto;

import com.minton.match.notification.domain.Device;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 기기 등록 지우기 (S13, app R11 ④). 토큰 없이 부른다. */
public record DeviceUnregisterRequest(
        @NotBlank(message = "기기 정보를 다시 확인해 주세요")
                @Size(max = Device.MAX_INSTALLATION_ID_LENGTH, message = "기기 정보를 다시 확인해 주세요")
                String installationId) {}
