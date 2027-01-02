package com.minton.match.notification.web;

import com.minton.match.common.support.ConcurrencyRetry;
import com.minton.match.common.web.CurrentMember;
import com.minton.match.notification.service.DeviceService;
import com.minton.match.notification.web.dto.DeviceRegisterRequest;
import com.minton.match.notification.web.dto.DeviceUnregisterRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 푸시 받을 기기 (S13).
 *
 * <p>등록은 {@code /members/me} 밑, 지우기는 {@code /devices} 밑이다. <b>지우는 쪽은 토큰을 받지 않는다</b> —
 * 로그인이 저절로 풀린 기기도 자기 등록을 지울 수 있어야 하기 때문이다 (app R11 ④). 같은 묶음에 두면 인증 규칙이 섞인다.
 */
@Tag(name = "device", description = "푸시 받을 기기 (S13)")
@Validated
@RestController
public class DeviceController {

    private final DeviceService deviceService;
    private final ConcurrencyRetry concurrencyRetry;

    public DeviceController(DeviceService deviceService, ConcurrencyRetry concurrencyRetry) {
        this.deviceService = deviceService;
        this.concurrencyRetry = concurrencyRetry;
    }

    @Operation(
            summary = "푸시 받을 기기 등록하기",
            description = "Firebase 설치 ID를 등록한다. 같은 값을 다시 보내면 갱신한다 (S13)")
    @PostMapping("/api/v1/members/me/devices")
    public ResponseEntity<Void> register(@Valid @RequestBody DeviceRegisterRequest request) {
        // 여기에는 트랜잭션을 걸지 않는다. 회원 행을 잠그므로 경합이 날 수 있고,
        // 다시 할 때 트랜잭션이 새로 시작해야 한다
        Long memberId = CurrentMember.id();
        java.time.Instant issuedAt = CurrentMember.issuedAt();
        boolean created = concurrencyRetry.call(
                "기기 등록",
                () -> deviceService.register(
                        memberId, issuedAt, request.installationId(), request.platform(), request.appVersion()));
        return ResponseEntity.status(created ? HttpStatus.CREATED : HttpStatus.OK).build();
    }

    @Operation(
            summary = "기기 등록 지우기",
            description = "이 기기로 알림이 오지 않게 한다. 토큰 없이 부를 수 있다 (S13)")
    @PostMapping("/api/v1/devices/unregister")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.NO_CONTENT)
    public void unregister(@Valid @RequestBody DeviceUnregisterRequest request) {
        deviceService.unregister(request.installationId());
    }
}
