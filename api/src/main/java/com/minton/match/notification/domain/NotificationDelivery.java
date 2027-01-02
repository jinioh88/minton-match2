package com.minton.match.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

/**
 * 알림 하나를 어느 기기에 보냈는지 (S13).
 *
 * <p><b>왜 기기마다 기록하는가.</b> 기기 둘 가운데 하나만 실패했을 때 다시 보내면 <b>성공한 기기에 두 번
 * 간다.</b> 알림 단위로만 기록하면 어디까지 갔는지 알 수 없다. 테이블이 하나 늘지만 "두 번 가지 않는다"를
 * 지키려면 필요하다 (2027-01-01에 공통 세션이 짚음).
 *
 * <p>{@code (알림, 기기)}에 유니크 제약을 둔다. 회수해서 다시 보내도 이미 보낸 기기는 건너뛴다.
 *
 * <p>기기는 번호로만 가리킨다. 실패한 설치 ID는 기기 행이 지워지므로(FCM의 {@code UNREGISTERED}),
 * 관계를 걸면 지울 때 걸린다.
 */
@Entity
@Table(
        name = "notification_delivery",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_notification_delivery",
                        columnNames = {"notification_id", "device_id"}))
public class NotificationDelivery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "notification_id", nullable = false)
    private Long notificationId;

    @Column(name = "device_id", nullable = false)
    private Long deviceId;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    protected NotificationDelivery() {}

    private NotificationDelivery(Long notificationId, Long deviceId, Instant sentAt) {
        this.notificationId = notificationId;
        this.deviceId = deviceId;
        this.sentAt = sentAt;
    }

    /** 이 기기에 보냈다고 남긴다. <b>성공한 것만 남긴다</b> — 실패한 기기는 다시 보내야 한다. */
    public static NotificationDelivery sent(Long notificationId, Long deviceId, Instant sentAt) {
        return new NotificationDelivery(notificationId, deviceId, sentAt);
    }

    public Long notificationId() {
        return notificationId;
    }

    public Long deviceId() {
        return deviceId;
    }
}
