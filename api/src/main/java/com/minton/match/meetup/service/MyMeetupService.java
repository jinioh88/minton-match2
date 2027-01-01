package com.minton.match.meetup.service;

import com.minton.match.meetup.domain.Application;
import com.minton.match.meetup.domain.ApplicationStatus;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.Participant;
import com.minton.match.meetup.repository.ApplicationRepository;
import com.minton.match.meetup.repository.MyMeetupRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 내가 올리거나 신청하거나 참가한 모임 (S12, A10). */
@Service
public class MyMeetupService {

    private final MyMeetupRepository myMeetupRepository;
    private final ApplicationRepository applicationRepository;
    private final MeetupViewFactory viewFactory;
    private final MeetupPolicy policy;
    private final Clock clock;

    public MyMeetupService(
            MyMeetupRepository myMeetupRepository,
            ApplicationRepository applicationRepository,
            MeetupViewFactory viewFactory,
            MeetupPolicy policy,
            Clock clock) {
        this.myMeetupRepository = myMeetupRepository;
        this.applicationRepository = applicationRepository;
        this.viewFactory = viewFactory;
        this.policy = policy;
        this.clock = clock;
    }

    /**
     * 내 모임을 나눠 불러온다.
     *
     * <p>한 모임은 <b>한 번만</b> 나온다. 취소하고 다시 신청해 기록이 여럿이어도 가장 최근 것만 담는다 (D38).
     */
    @Transactional(readOnly = true)
    public Page find(Long memberId, Set<MyMeetupRole> roles, MyMeetupWhen when, String encodedCursor, Integer size) {
        Instant now = clock.instant();
        int limit = policy.pageSize(size);
        Set<MyMeetupRole> wanted = roles == null || roles.isEmpty() ? EnumSet.allOf(MyMeetupRole.class) : roles;
        MeetupCursor cursor = encodedCursor == null ? null : MeetupCursor.decode(encodedCursor);
        Instant cursorStartAt = cursor == null ? null : cursor.startAt();
        Long cursorId = cursor == null ? null : cursor.id();

        boolean host = wanted.contains(MyMeetupRole.HOST);
        boolean applicant = wanted.contains(MyMeetupRole.APPLICANT);
        boolean participant = wanted.contains(MyMeetupRole.PARTICIPANT);

        List<Meetup> meetups = when == MyMeetupWhen.PAST
                ? myMeetupRepository.findPast(
                        memberId, host, applicant, participant, now, cursorStartAt, cursorId, Limit.of(limit))
                : myMeetupRepository.findUpcoming(
                        memberId, host, applicant, participant, now, cursorStartAt, cursorId, Limit.of(limit));

        return new Page(toItems(memberId, meetups), nextCursor(meetups, limit));
    }

    private List<Item> toItems(Long memberId, List<Meetup> meetups) {
        if (meetups.isEmpty()) {
            return List.of();
        }
        List<Long> meetupIds = meetups.stream().map(Meetup::id).toList();

        // 기록이 여럿일 수 있으므로 최근 것만 남긴다. 쿼리가 최근 순서라 처음 것이 최근이다
        Map<Long, Application> latestApplications = new HashMap<>();
        myMeetupRepository
                .findMyApplications(memberId, meetupIds)
                .forEach(application -> latestApplications.putIfAbsent(application.meetupId(), application));
        Map<Long, Participant> latestParticipations = new HashMap<>();
        myMeetupRepository
                .findMyParticipations(memberId, meetupIds)
                .forEach(participant -> latestParticipations.putIfAbsent(participant.meetupId(), participant));

        Map<Long, Integer> pendingCounts = pendingCounts(memberId, meetups);
        List<MeetupView> views = viewFactory.create(meetups);

        List<Item> items = new ArrayList<>(views.size());
        for (MeetupView view : views) {
            Long meetupId = view.id();
            boolean hosted = view.meetup().isHostedBy(memberId);
            // 주최자는 자기 모임에서 HOST만 가진다 (D55)
            List<MyMeetupRole> roles = new ArrayList<>();
            if (hosted) {
                roles.add(MyMeetupRole.HOST);
            } else {
                if (latestApplications.containsKey(meetupId)) {
                    roles.add(MyMeetupRole.APPLICANT);
                }
                if (latestParticipations.containsKey(meetupId)) {
                    roles.add(MyMeetupRole.PARTICIPANT);
                }
            }
            items.add(new Item(
                    view,
                    roles,
                    hosted ? null : latestApplications.get(meetupId),
                    hosted ? null : latestParticipations.get(meetupId),
                    pendingCounts.get(meetupId)));
        }
        return items;
    }

    /** 주최자에게 보여줄 `승인할 신청 수` (A10). */
    private Map<Long, Integer> pendingCounts(Long memberId, List<Meetup> meetups) {
        List<Long> hostedIds = meetups.stream()
                .filter(meetup -> meetup.isHostedBy(memberId))
                .map(Meetup::id)
                .toList();
        if (hostedIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Integer> counts = new HashMap<>();
        hostedIds.forEach(id -> counts.put(id, 0));
        applicationRepository
                .countByMeetupIds(hostedIds, ApplicationStatus.PENDING)
                .forEach(row -> counts.put(row.getMeetupId(), (int) row.getCount()));
        return counts;
    }

    private String nextCursor(List<Meetup> meetups, int limit) {
        if (meetups.size() < limit) {
            return null;
        }
        Meetup last = meetups.getLast();
        return new MeetupCursor(null, last.startAt(), last.id()).encode();
    }

    /**
     * 내 모임 한 건.
     *
     * @param pendingApplicationCount 주최자일 때만 채운다
     */
    public record Item(
            MeetupView view,
            List<MyMeetupRole> roles,
            Application application,
            Participant participation,
            Integer pendingApplicationCount) {}

    /** 나눠 불러온 한 쪽. */
    public record Page(List<Item> items, String nextCursor) {}
}
