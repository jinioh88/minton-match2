package com.minton.match.meetup.service;

import com.minton.match.common.support.Kst;
import com.minton.match.meetup.domain.Application;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupChangedField;
import com.minton.match.meetup.domain.MeetupSlot;
import com.minton.match.meetup.domain.Participant;
import com.minton.match.member.domain.Member;
import com.minton.match.notification.domain.NotificationScreen;
import com.minton.match.notification.domain.NotificationType;
import com.minton.match.notification.service.NotificationWriter;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 모임에서 생긴 일을 알림으로 남긴다 (S13, G1).
 *
 * <p><b>부르는 쪽의 트랜잭션에서 저장만 한다.</b> 보내는 것은 발송기가 따로 한다
 * ([01-overview.md](../../../../../../../../docs/architecture/01-overview.md)의 `알림`). 그래서 승인이나
 * 수정이 FCM을 기다리지 않고, 발송이 늦거나 실패해도 그 요청이 느려지거나 실패하지 않는다.
 *
 * <p><b>반드시 모집 글 행을 잠근 뒤에 부른다.</b> 받을 사람을 읽는 조회가 잠금보다 앞서면 안 된다(ADR 0004).
 *
 * <p>알림 묶음이 아니라 여기(모임 쪽)에 둔 이유는 <b>기대는 방향을 한쪽으로 두기 위해서다.</b> 문구와 받을
 * 사람은 모임을 알아야 정할 수 있지만, 알림 묶음은 모임을 몰라도 된다.
 *
 * <p>문구는 G8을 따른다 — <b>모임의 일시와 동네, 무슨 일이 생겼는지만</b> 적는다. 잠금 화면에 보이므로
 * 닉네임과 한마디, 내보낸 이유는 넣지 않는다.
 */
@Component
public class MeetupNotifier {

    private final NotificationWriter writer;

    public MeetupNotifier(NotificationWriter writer) {
        this.writer = writer;
    }

    /** 주최자에게: 새 신청이 왔다 (S07). */
    public void applicationReceived(Application application, Instant now) {
        Meetup meetup = application.meetup();
        write(
                meetup.host(),
                NotificationType.APPLICATION_RECEIVED,
                NotificationScreen.MEETUP_MANAGE,
                "새 신청이 왔어요",
                meetup,
                meetup.id(),
                application.id(),
                null,
                NotificationWriter.dedupeKey(
                        NotificationType.APPLICATION_RECEIVED, meetup.hostId(), application.id()),
                now);
    }

    /** 신청자에게: 승인됐다 (S08). */
    public void applicationApproved(Application application, Instant now) {
        Meetup meetup = application.meetup();
        write(
                application.member(),
                NotificationType.APPLICATION_APPROVED,
                NotificationScreen.MEETUP_DETAIL,
                "신청이 승인됐어요",
                meetup,
                meetup.id(),
                application.id(),
                null,
                NotificationWriter.dedupeKey(
                        NotificationType.APPLICATION_APPROVED, application.memberId(), application.id()),
                now);
    }

    /** 신청자에게: 거절됐다 (S08). 문구는 디자인 시스템의 것을 쓴다. */
    public void applicationRejected(Application application, Instant now) {
        Meetup meetup = application.meetup();
        write(
                application.member(),
                NotificationType.APPLICATION_REJECTED,
                NotificationScreen.MEETUP_DETAIL,
                "이번에는 함께하지 못해요",
                meetup,
                meetup.id(),
                application.id(),
                null,
                NotificationWriter.dedupeKey(
                        NotificationType.APPLICATION_REJECTED, application.memberId(), application.id()),
                now);
    }

    /**
     * 주최자에게: 참가자가 취소했다 (S10, C4).
     *
     * <p><b>승인 전의 신청 취소는 알리지 않는다</b> (N12). 자리가 바뀌지 않았고 모임 관리에서 신청이 사라진
     * 것을 볼 수 있다. 그래서 이 메서드는 참가 취소에서만 부른다.
     */
    public void participantCanceled(Participant participant, Instant now) {
        Meetup meetup = participant.meetup();
        write(
                meetup.host(),
                NotificationType.PARTICIPANT_CANCELED,
                NotificationScreen.MEETUP_MANAGE,
                "참가자가 취소했어요",
                meetup,
                meetup.id(),
                null,
                participant.id(),
                NotificationWriter.dedupeKey(
                        NotificationType.PARTICIPANT_CANCELED, meetup.hostId(), participant.id()),
                now);
    }

    /** 내보내진 사람에게 (C11, N4). <b>고른 이유는 푸시에 넣지 않는다</b> — 잠금 화면에 보인다(G8). */
    public void participantRemoved(Participant participant, Instant now) {
        Meetup meetup = participant.meetup();
        write(
                participant.member(),
                NotificationType.PARTICIPANT_REMOVED,
                NotificationScreen.MEETUP_DETAIL,
                "주최자가 참가를 취소했어요",
                meetup,
                meetup.id(),
                null,
                participant.id(),
                NotificationWriter.dedupeKey(
                        NotificationType.PARTICIPANT_REMOVED, participant.memberId(), participant.id()),
                now);
    }

    /**
     * 기다리는 신청자와 참가자에게: 일시나 장소가 바뀌었다 (B4).
     *
     * <p>중복 방지 값에 <b>판</b>이 들어간다. 같은 내용을 다시 저장하면 판이 오르지 않으므로 알림도 다시 가지
     * 않는다 (web R9 ⑤).
     */
    public void meetupUpdated(Meetup meetup, Member receiver, Set<MeetupChangedField> changed, Instant now) {
        write(
                receiver,
                NotificationType.MEETUP_UPDATED,
                NotificationScreen.MEETUP_DETAIL,
                updatedTitle(changed),
                meetup,
                meetup.id(),
                null,
                null,
                NotificationWriter.dedupeKey(
                        NotificationType.MEETUP_UPDATED, receiver.id(), meetup.id(), meetup.version()),
                now);
    }

    /** 기다리는 신청자와 참가자에게: 주최자가 글을 취소했다 (S11). */
    public void meetupCanceled(Meetup meetup, Member receiver, Instant now) {
        write(
                receiver,
                NotificationType.MEETUP_CANCELED,
                NotificationScreen.MEETUP_DETAIL,
                "모임이 취소됐어요",
                meetup,
                meetup.id(),
                null,
                null,
                NotificationWriter.dedupeKey(NotificationType.MEETUP_CANCELED, receiver.id(), meetup.id()),
                now);
    }

    /**
     * 모임 전 안내 (N6). 주최자와 참가자에게 <b>전날 저녁 8시에 한 번</b>.
     *
     * <p>여는 화면이 받는 사람에 따라 다르다 — 주최자는 모임 관리, 참가자는 상세다(app의 화면 제안).
     * 종류만으로는 정해지지 않아 알림마다 저장한다.
     *
     * <p>중복 방지 값에 <b>시작 날짜</b>가 들어간다. 안내한 뒤 모임을 다른 날로 옮기면 새 날짜의 전날에 다시
     * 간다. 같은 날 안에서 시각만 옮긴 것은 다시 보내지 않는다.
     */
    public void meetupReminder(Meetup meetup, Member receiver, Instant now) {
        boolean host = meetup.isHostedBy(receiver.id());
        write(
                receiver,
                NotificationType.MEETUP_REMINDER,
                host ? NotificationScreen.MEETUP_MANAGE : NotificationScreen.MEETUP_DETAIL,
                "내일 모임이 있어요",
                meetup,
                meetup.id(),
                null,
                null,
                NotificationWriter.dedupeKey(
                        NotificationType.MEETUP_REMINDER,
                        receiver.id(),
                        meetup.id(),
                        Kst.dateOf(meetup.startAt())),
                now);
    }

    /**
     * 조건이 맞는 회원에게: 갈 수 있는 자리가 났다 (S14, B8).
     *
     * <p>중복 방지 값에 <b>구간 번호와 자리 세대</b>가 들어간다 (N13). 자리가 계속 남아 있던 글은 세대가
     * 그대로여서 다시 가지 않고, 찼다가 다시 열린 글은 세대가 올라 다시 간다. 글이 아니라 구간으로 세는 이유는
     * "갈 수 있는 자리"가 내 급수가 드는 구간의 자리이기 때문이다.
     *
     * <p>조용한 시간(N7)과 하루 한도(N8, N13)는 여기서 보지 않는다 — <b>보낼 때마다</b> 봐야 해서 발송기
     * 쪽의 문이 본다.
     */
    public void seatAvailable(Meetup meetup, MeetupSlot slot, Member receiver, Instant now) {
        write(
                receiver,
                NotificationType.SEAT_AVAILABLE,
                NotificationScreen.MEETUP_DETAIL,
                "갈 수 있는 모임에 자리가 있어요",
                meetup,
                meetup.id(),
                null,
                null,
                NotificationWriter.dedupeKey(
                        NotificationType.SEAT_AVAILABLE, receiver.id(), slot.id(), slot.openGeneration()),
                now);
    }

    /**
     * 무엇이 바뀌었는지 (B4). 일시와 장소만 알린다.
     *
     * <p>동네가 바뀐 것도 `장소`로 묶는다. 받는 사람에게는 둘 다 "어디서 치는지"가 바뀐 것이다.
     */
    private String updatedTitle(Set<MeetupChangedField> changed) {
        boolean time = changed.contains(MeetupChangedField.START_AT) || changed.contains(MeetupChangedField.END_AT);
        boolean place =
                changed.contains(MeetupChangedField.PLACE_NAME) || changed.contains(MeetupChangedField.AREA);
        if (time && place) {
            return "모임 일시와 장소가 바뀌었어요";
        }
        return time ? "모임 일시가 바뀌었어요" : "모임 장소가 바뀌었어요";
    }

    private void write(
            Member receiver,
            NotificationType type,
            NotificationScreen screen,
            String title,
            Meetup meetup,
            Long meetupId,
            Long applicationId,
            Long participantId,
            String dedupeKey,
            Instant now) {
        writer.write(
                receiver,
                type,
                screen,
                title,
                body(meetup),
                meetupId,
                applicationId,
                participantId,
                dedupeKey,
                now,
                now);
    }

    /**
     * 알림의 본문. <b>늘 {@code 일시 · 동네}다</b> (G8).
     *
     * <p>예: {@code 토 1/16 14:00 · 은평구}. 화면과 같은 꼴이다.
     */
    static String body(Meetup meetup) {
        ZonedDateTime kst = meetup.startAt().atZone(Kst.ZONE);
        String dayOfWeek = kst.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.KOREAN);
        return "%s %d/%d %02d:%02d · %s"
                .formatted(
                        dayOfWeek,
                        kst.getMonthValue(),
                        kst.getDayOfMonth(),
                        kst.getHour(),
                        kst.getMinute(),
                        meetup.area().areaName());
    }
}
