package com.minton.match.notification.domain;

import com.minton.match.member.domain.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

/**
 * 푸시를 받을 기기 (S13).
 *
 * <p>담는 것은 <b>Firebase 설치 ID(FID)</b>다. 등록 토큰이 아니다 — FCM이 등록 토큰 대신 설치 ID를 보낼 대상으로 받고,
 * HTTP v1의 {@code token}과 Admin SDK의 {@code setToken}은 더는 권하지 않는다
 * (<a href="https://firebase.google.com/docs/cloud-messaging/migrate/tokens-to-fids">마이그레이션 문서</a>,
 * Java Admin SDK 9.10.0에서 deprecated). 새로 만드는 서비스이므로 설치 ID만 쓰고 둘을 섞지 않는다.
 *
 * <p><b>설치 ID 하나는 한 회원에게만 달린다.</b> 기기를 빌려주거나 계정을 바꿔 로그인하면 앞사람의 등록을 지운다(app R11 ②).
 * 유니크 제약으로 지킨다.
 *
 * <p>로그아웃하면 그 회원의 기기를 모두 지운다.
 */
@Entity
@Table(
        name = "device",
        uniqueConstraints = @UniqueConstraint(name = "uk_device_installation", columnNames = "installation_id"),
        indexes = @Index(name = "idx_device_member", columnList = "member_id"))
public class Device {

    /** 설치 ID의 길이는 문서에 정해져 있지 않아 넉넉히 둔다. */
    public static final int MAX_INSTALLATION_ID_LENGTH = 200;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(name = "member_id", nullable = false, insertable = false, updatable = false)
    private Long memberId;

    /** Firebase 설치 ID. 앱이 FCM 등록을 마친 뒤 받은 값이다. */
    @Column(name = "installation_id", nullable = false, length = MAX_INSTALLATION_ID_LENGTH)
    private String installationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DevicePlatform platform;

    /** 앱 판. 어떤 판에서 알림이 안 간다는 신고를 가릴 때 쓴다. 화면에는 쓰지 않는다. */
    @Column(name = "app_version", length = 20)
    private String appVersion;

    @Column(name = "registered_at", nullable = false)
    private Instant registeredAt;

    /** 마지막으로 등록을 갱신한 시각. 기기가 10개를 넘으면 오래된 것부터 지우는 기준이다. */
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Device() {}

    private Device(Member member, String installationId, DevicePlatform platform, String appVersion, Instant now) {
        this.member = member;
        this.memberId = member.id();
        this.installationId = installationId;
        this.platform = platform;
        this.appVersion = appVersion;
        this.registeredAt = now;
        this.updatedAt = now;
    }

    public static Device register(
            Member member, String installationId, DevicePlatform platform, String appVersion, Instant now) {
        return new Device(member, installationId, platform, appVersion, now);
    }

    /**
     * 이미 있는 등록을 갱신한다. 앱은 켤 때마다 보내도 된다.
     *
     * <p>회원까지 바꾼다. 같은 기기에 다른 계정으로 로그인하면 <b>행을 새로 만들지 않고 주인을 옮긴다</b> —
     * 설치 ID가 유니크라 새로 만들 수 없고, 앞사람의 등록은 어차피 지워야 한다(app R11 ②).
     */
    public void refresh(Member member, DevicePlatform platform, String appVersion, Instant now) {
        this.member = member;
        this.memberId = member.id();
        this.platform = platform;
        this.appVersion = appVersion;
        this.updatedAt = now;
    }

    public Long id() {
        return id;
    }

    public Long memberId() {
        return memberId;
    }

    public String installationId() {
        return installationId;
    }

    public DevicePlatform platform() {
        return platform;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
