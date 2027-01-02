package com.minton.match.notification.service;

import com.minton.match.member.domain.Member;
import com.minton.match.notification.domain.Notification;
import com.minton.match.notification.domain.NotificationScreen;
import com.minton.match.notification.domain.NotificationType;
import com.minton.match.notification.repository.NotificationRepository;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 보낼 알림을 저장한다 (S13).
 *
 * <p><b>승인이나 수정과 같은 트랜잭션에서 부른다</b>
 * ([01-overview.md](../../../../../../../../docs/architecture/01-overview.md)의 `알림`). 변경과 알림이 함께
 * 저장되거나 함께 되돌려진다. 보내는 것은 {@link NotificationDispatcher}가 따로 한다.
 *
 * <p><b>중복 방지 값이 이미 있으면 조용히 넘어간다.</b> 같은 일을 두 번 시켜도 알림은 한 번만 간다.
 *
 * <p>먼저 찾아보고 넣는 이유는, 유니크 제약에 걸려 예외가 나면 <b>부르는 쪽의 트랜잭션까지 되돌려지기</b>
 * 때문이다. 승인이 알림 때문에 실패하면 안 된다. 같은 값이 동시에 들어올 일은 없다 — 알림을 만드는 쓰기는
 * 모두 모집 글 행을 잠그고 있어서 한 번에 하나씩 지나간다. 제약은 그래도 어긋났을 때 조용히 두 번 가지 않게
 * 하는 마지막 그물이다.
 */
@Component
public class NotificationWriter {

    private final NotificationRepository notificationRepository;
    private final NotificationTrigger trigger;

    public NotificationWriter(NotificationRepository notificationRepository, NotificationTrigger trigger) {
        this.notificationRepository = notificationRepository;
        this.trigger = trigger;
    }

    /**
     * 알림을 저장한다. 같은 중복 방지 값이 이미 있으면 아무것도 하지 않는다.
     *
     * @param sendAfter 이 시각이 지나야 보낸다. {@code now}와 같으면 바로 보낸다
     * @return 새로 저장했으면 그 알림, 이미 있었으면 비어 있다
     */
    public Optional<Notification> write(
            Member receiver,
            NotificationType type,
            NotificationScreen screen,
            String title,
            String body,
            Long meetupId,
            Long applicationId,
            Long participantId,
            String dedupeKey,
            Instant now,
            Instant sendAfter) {
        if (dedupeKey != null && notificationRepository.findByDedupeKey(dedupeKey).isPresent()) {
            return Optional.empty();
        }
        Notification notification = notificationRepository.save(Notification.builder()
                .to(receiver)
                .type(type)
                .screen(screen)
                .text(title, body)
                .meetupId(meetupId)
                .applicationId(applicationId)
                .participantId(participantId)
                .dedupeKey(dedupeKey)
                .at(now, sendAfter)
                .build());
        // 커밋된 뒤에 한 번 깨운다. 실패해도 폴링이 집으므로 알림을 잃지 않는다
        trigger.wakeAfterCommit();
        return Optional.of(notification);
    }

    /**
     * 중복 방지 값을 만든다 — {@code 종류:회원:관련 번호}.
     *
     * <p>무엇을 `관련 번호`에 넣을지는 종류마다 다르다.
     *
     * <ul>
     *   <li>신청·승인·거절: 신청 번호. 같은 신청에 두 번 가지 않는다
     *   <li>참가 취소·내보내기: 참가 번호
     *   <li>글 취소: 글 번호
     *   <li>글 변경: 글 번호와 <b>판</b>. 같은 내용을 다시 저장하면 판이 오르지 않아 알림도 다시 가지 않는다
     *   <li>모임 전 안내: 글 번호와 <b>시작 날짜</b>. 안내한 뒤 다른 날로 옮기면 새 날짜의 전날에 다시 간다
     *   <li>빈자리: 구간 번호와 <b>자리 세대</b> (N13). 자리가 찼다가 다시 열리면 세대가 올라 다시 간다
     * </ul>
     */
    public static String dedupeKey(NotificationType type, Long memberId, Object... parts) {
        StringBuilder key = new StringBuilder(type.name()).append(':').append(memberId);
        for (Object part : parts) {
            key.append(':').append(part);
        }
        return key.toString();
    }
}
