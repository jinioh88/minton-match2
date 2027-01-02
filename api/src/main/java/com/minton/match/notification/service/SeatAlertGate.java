package com.minton.match.notification.service;

import com.minton.match.common.support.Kst;
import com.minton.match.notification.domain.Notification;
import com.minton.match.notification.domain.NotificationType;
import com.minton.match.notification.repository.NotificationRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import org.springframework.stereotype.Component;

/**
 * 빈자리 알림을 지금 보내도 되는지 (N7, N8, N13).
 *
 * <p><b>보낼 때마다 본다.</b> 만들 때 한 번만 보면, 다시 해 보다 밤 10시를 넘긴 알림이 한밤중에 나간다
 * (2027-01-01에 공통 세션이 짚음).
 *
 * <p>빈자리 알림이 아니면 늘 바로 보낸다. 나머지 알림은 밤에도 바로 보낸다(N7).
 *
 * <p><b>자리가 아직 남아 있는지도 본다</b> (N7 — "아침에도 자리가 남아 있으면 보낸다"). 모집 글을 읽어야
 * 알 수 있어서 {@link SeatAvailability}로 묻는다 — 알림 묶음이 모임을 모르게 하려는 것이다.
 */
@Component
public class SeatAlertGate {

    /** 조용한 시간의 시작 — 밤 10시부터 보내지 않는다 (N7). */
    static final LocalTime QUIET_FROM = LocalTime.of(22, 0);

    /** 조용한 시간의 끝 — 아침 8시부터 보낸다 (N7). */
    static final LocalTime QUIET_UNTIL = LocalTime.of(8, 0);

    /** 한 사람에게 하루 몇 건까지 (N8). */
    static final int MAX_PER_DAY = 5;

    /** 같은 글은 한 사람에게 하루 몇 번까지 (N13). */
    static final int MAX_PER_MEETUP_PER_DAY = 1;

    private final NotificationRepository notificationRepository;
    private final SeatAvailability seatAvailability;

    public SeatAlertGate(NotificationRepository notificationRepository, SeatAvailability seatAvailability) {
        this.notificationRepository = notificationRepository;
        this.seatAvailability = seatAvailability;
    }

    public Decision decide(Notification notification, Instant now) {
        if (!notification.type().isSeatAlert()) {
            return Decision.send();
        }
        Instant quietUntil = quietHoursEnd(now);
        if (quietUntil != null) {
            return Decision.postponeTo(quietUntil);
        }
        // 미루는 사이에, 또 만든 뒤 집기까지 몇 초 사이에 자리가 찰 수 있다 (N7)
        if (!seatAvailability.hasSeatFor(notification.meetupId(), notification.memberId(), now)) {
            return Decision.skip("자리가 남아 있지 않음 (N7)");
        }

        LocalDate today = Kst.today(now);
        Instant from = Kst.startOfDay(today);
        Instant to = Kst.endOfDayExclusive(today);

        long sameMeetup = notificationRepository.countSentForMeetupBetween(
                notification.memberId(), notification.meetupId(), NotificationType.SEAT_AVAILABLE, from, to);
        if (sameMeetup >= MAX_PER_MEETUP_PER_DAY) {
            return Decision.skip("같은 글을 오늘 이미 알림 (N13)");
        }

        long today0 = notificationRepository.countSentBetween(
                notification.memberId(), NotificationType.SEAT_AVAILABLE, from, to);
        if (today0 >= MAX_PER_DAY) {
            return Decision.skip("하루 " + MAX_PER_DAY + "건을 넘음 (N8)");
        }
        return Decision.send();
    }

    /**
     * 지금이 조용한 시간이면 <b>다음에 오는 아침 8시</b>, 아니면 {@code null} (N7).
     *
     * <p>`그날 아침 8시`가 아니다 — 밤 11시에 보면 그 시각은 이미 지났다.
     */
    private Instant quietHoursEnd(Instant now) {
        ZonedDateTime kst = now.atZone(Kst.ZONE);
        LocalTime time = kst.toLocalTime();
        boolean night = !time.isBefore(QUIET_FROM);
        boolean earlyMorning = time.isBefore(QUIET_UNTIL);
        if (!night && !earlyMorning) {
            return null;
        }
        // 밤 10시~자정이면 다음 날 아침, 자정~아침 8시면 그날 아침이다
        LocalDate morning = night ? kst.toLocalDate().plusDays(1) : kst.toLocalDate();
        return morning.atTime(QUIET_UNTIL).atZone(Kst.ZONE).toInstant();
    }

    /**
     * 보낼지, 미룰지, 그만둘지.
     *
     * @param postponeTo 이 시각으로 미룬다. {@code null}이면 미루지 않는다
     * @param skipReason 보내지 않는 이유. {@code null}이면 보낸다
     */
    public record Decision(Instant postponeTo, String skipReason) {

        static Decision send() {
            return new Decision(null, null);
        }

        static Decision postponeTo(Instant when) {
            return new Decision(when, null);
        }

        static Decision skip(String reason) {
            return new Decision(null, reason);
        }
    }
}
