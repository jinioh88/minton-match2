package com.minton.match.meetup.service;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupSlot;
import com.minton.match.meetup.domain.ParticipationStatus;
import com.minton.match.common.error.BusinessException;
import com.minton.match.meetup.error.MeetupErrorCode;
import com.minton.match.meetup.repository.MeetupRepository;
import com.minton.match.meetup.repository.ParticipantRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 모집 글에 참가 인원을 붙여 {@link MeetupView}로 만든다.
 *
 * <p>여러 글을 한 번에 받아 <b>조회 두 번</b>으로 끝낸다. 글마다 세면 카드 스무 장에 조회가 마흔 번 더 나간다.
 */
@Component
public class MeetupViewFactory {

    private final ParticipantRepository participantRepository;
    private final MeetupRepository meetupRepository;

    public MeetupViewFactory(ParticipantRepository participantRepository, MeetupRepository meetupRepository) {
        this.participantRepository = participantRepository;
        this.meetupRepository = meetupRepository;
    }

    /**
     * 글 번호로 읽어 만든다.
     *
     * <p>쓰기를 마친 뒤 응답을 만들 때 쓴다. 그 쓰기에는 트랜잭션을 걸 수 없어(잠금 경합 때 새 트랜잭션이 필요하다) 글이 이미
     * 떨어져 나와 있고, 구간을 건드리면 지연 로딩이 끊긴다. 여기서 다시 읽는다.
     */
    @Transactional(readOnly = true)
    public MeetupView byId(Long meetupId) {
        return of(meetupRepository
                .findById(meetupId)
                .orElseThrow(() -> new BusinessException(MeetupErrorCode.MEETUP_NOT_FOUND, String.valueOf(meetupId))));
    }

    public MeetupView of(Meetup meetup) {
        return create(List.of(meetup)).getFirst();
    }

    public List<MeetupView> create(List<Meetup> meetups) {
        if (meetups.isEmpty()) {
            return List.of();
        }
        List<Long> meetupIds = meetups.stream().map(Meetup::id).toList();
        List<Long> slotIds = meetups.stream()
                .flatMap(meetup -> meetup.slots().stream())
                .map(MeetupSlot::id)
                .toList();

        Map<Long, Integer> takenBySlot = new HashMap<>();
        if (!slotIds.isEmpty()) {
            participantRepository
                    .countBySlotIds(slotIds, ParticipationStatus.JOINED)
                    .forEach(row -> takenBySlot.put(row.getSlotId(), (int) row.getCount()));
        }

        Map<Long, Map<SkillLevel, Integer>> compositionByMeetup = new HashMap<>();
        participantRepository
                .countSkillLevels(meetupIds, ParticipationStatus.JOINED)
                .forEach(row -> compositionByMeetup
                        .computeIfAbsent(row.getMeetupId(), key -> new HashMap<>())
                        .merge(row.getSkillLevel(), (int) row.getCount(), Integer::sum));

        return meetups.stream()
                .map(meetup -> new MeetupView(
                        meetup,
                        takenBySlot,
                        compositionByMeetup.getOrDefault(meetup.id(), Map.of())))
                .toList();
    }
}
