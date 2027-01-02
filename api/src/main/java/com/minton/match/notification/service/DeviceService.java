package com.minton.match.notification.service;

import com.minton.match.common.error.BusinessException;
import com.minton.match.member.domain.Member;
import com.minton.match.member.error.MemberErrorCode;
import com.minton.match.member.repository.MemberRepository;
import com.minton.match.notification.domain.Device;
import com.minton.match.notification.domain.DevicePlatform;
import com.minton.match.notification.error.NotificationErrorCode;
import com.minton.match.notification.repository.DeviceRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 푸시 받을 기기를 등록하고 지운다 (S13).
 *
 * <p>담는 값은 <b>Firebase 설치 ID</b>다. 자세한 것은 {@link Device}에 적었다.
 *
 * <p><b>등록은 회원 행을 잠그는 조회로 트랜잭션을 시작한다</b>(ADR 0004). 로그아웃도 같은 행을 잠그므로
 * 둘이 겹치지 않는다. 잠그지 않았을 때는 <b>등록이 마지막 로그아웃 시각을 읽은 뒤 로그아웃이 끝나고, 그 뒤에
 * 등록이 저장돼 로그아웃했는데 기기가 남았다</b> (2027-01-02에 공통 세션이 찾음). app R13 ①이 막으려던 것과
 * 같은 결과다.
 *
 * <p>잠금 경합이 날 수 있으므로 <b>트랜잭션 바깥의 {@code ConcurrencyRetry}를 거쳐 불러야 한다.</b>
 */
@Service
public class DeviceService {

    /** 한 회원이 등록할 수 있는 기기 수. 넘으면 오래 갱신되지 않은 것부터 지운다. */
    public static final int MAX_DEVICES_PER_MEMBER = 10;

    private final DeviceRepository deviceRepository;
    private final MemberRepository memberRepository;
    private final Clock clock;

    public DeviceService(DeviceRepository deviceRepository, MemberRepository memberRepository, Clock clock) {
        this.deviceRepository = deviceRepository;
        this.memberRepository = memberRepository;
        this.clock = clock;
    }

    /**
     * 기기를 등록하거나 갱신한다.
     *
     * @param tokenIssuedAt 지금 쓰는 접근 토큰이 발급된 시각. 마지막 로그아웃보다 앞서면 받지 않는다
     * @return 새로 등록했으면 {@code true}, 이미 있던 것을 갱신했으면 {@code false}
     */
    @Transactional
    public boolean register(
            Long memberId,
            Instant tokenIssuedAt,
            String installationId,
            DevicePlatform platform,
            String appVersion) {
        Instant now = clock.instant();
        // 잠금이 이 트랜잭션의 첫 조회여야 한다. 마지막 로그아웃 시각을 먼저 읽으면 그 시점으로 스냅숏이 굳어,
        // 그사이 끝난 로그아웃을 보지 못한다
        Member member = memberRepository
                .findByIdForUpdate(memberId)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));
        if (member.isTokenFromBeforeLogout(tokenIssuedAt)) {
            throw new BusinessException(NotificationErrorCode.LOGGED_OUT, "로그아웃 전에 발급된 토큰");
        }

        // 같은 설치 ID가 있으면 주인을 옮기고 갱신한다. 설치 ID가 유니크라 행을 새로 만들 수 없고,
        // 다른 회원이 등록했다면 앞사람의 등록은 어차피 지워야 한다 (app R11 ②)
        Device existing = deviceRepository.findByInstallationId(installationId).orElse(null);
        if (existing != null) {
            existing.refresh(member, platform, appVersion, now);
            return false;
        }

        try {
            deviceRepository.save(Device.register(member, installationId, platform, appVersion, now));
            deviceRepository.flush();
        } catch (DataIntegrityViolationException e) {
            // 두 **회원**이 같은 기기를 동시에 등록한 경우다. 회원 행을 잠가도 서로 다른 행이라 막히지 않는다.
            // 유니크 제약에 걸린 쪽은 다시 해서 위의 갱신으로 끝나야 한다
            throw new DeviceRegistrationRaceException(installationId, e);
        }
        trimOldest(memberId);
        return true;
    }

    /**
     * 이 기기로 알림이 오지 않게 한다. <b>토큰 없이 부를 수 있다</b> (app R11 ④).
     *
     * <p>로그인이 저절로 풀린 기기가 자기 등록을 지울 수 있어야 하기 때문이다. 설치 ID를 아는 것은 그 기기뿐이고,
     * 할 수 있는 일은 알림을 끊는 것뿐이라 다른 사람의 정보를 읽거나 바꾸지 못한다.
     *
     * <p>등록이 없어도 조용히 넘어간다. 여러 번 불러도, 동시에 불러도 같다 — 조건으로 한 번에 지우므로
     * 0건이어도 성공이다.
     */
    @Transactional
    public void unregister(String installationId) {
        deviceRepository.deleteByInstallationId(installationId);
    }

    /**
     * 로그아웃할 때 그 회원의 기기를 모두 지운다 (데이터 모델의 {@code device}, app R11 ③·D38).
     *
     * <p>로그아웃은 모든 기기에서 로그아웃시키므로 등록도 모두 지운다. <b>회원 행을 잠근 뒤에 부른다</b> —
     * 잠그는 것은 {@code AuthService.logout}이 한다.
     */
    @Transactional
    public void forgetAllOf(Long memberId) {
        deviceRepository.deleteAllByMemberId(memberId);
    }

    /**
     * 한 회원의 기기가 한도를 넘으면 오래 갱신되지 않은 것부터 지운다.
     *
     * <p>번호로 한 번에 지운다. 읽어 둔 엔티티를 하나씩 지우면, 같은 회원의 등록이 겹칠 때 그사이 지워진 행에서
     * 깨진다. 회원 행을 잠그므로 보통은 겹치지 않지만, 지우는 방식 자체를 안전하게 둔다.
     */
    private void trimOldest(Long memberId) {
        List<Device> devices = deviceRepository.findAllByMemberIdOrderByUpdatedAtAsc(memberId);
        int over = devices.size() - MAX_DEVICES_PER_MEMBER;
        if (over <= 0) {
            return;
        }
        List<Long> ids = devices.subList(0, over).stream().map(Device::id).toList();
        deviceRepository.deleteAllByIdIn(ids);
    }

    /**
     * 두 회원이 같은 기기를 동시에 등록하다 유니크 제약에 걸렸다.
     *
     * <p>{@code ConcurrencyFailureException}을 물려받아 {@code ConcurrencyRetry}가 다시 하게 한다. 다시 하면
     * 이미 들어간 행을 찾아 갱신으로 끝난다. 그냥 두면 {@code 500}이 나간다 (2027-01-02에 공통 세션이 찾음).
     */
    public static class DeviceRegistrationRaceException extends org.springframework.dao.ConcurrencyFailureException {

        public DeviceRegistrationRaceException(String installationId, Throwable cause) {
            super("같은 기기를 동시에 등록했다", cause);
        }
    }
}
