package com.minton.match.meetup.repository;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.common.support.Kst;
import com.minton.match.meetup.domain.GenderCondition;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupSlot;
import com.minton.match.meetup.domain.MeetupStatus;
import com.minton.match.meetup.domain.Participant;
import com.minton.match.meetup.domain.ParticipationStatus;
import com.minton.match.meetup.service.MeetupCursor;
import com.minton.match.meetup.service.MeetupSearchConditions;
import com.minton.match.meetup.service.MeetupViewer;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Repository;

/**
 * 모집 글 찾기 (S04).
 *
 * <p>조건이 여럿이고 서로 조합되므로 조건을 하나씩 붙이는 방식으로 쓴다.
 */
@Repository
public class MeetupSearchRepository {

    private final EntityManager entityManager;

    public MeetupSearchRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * 조건에 맞는 글을 자리표 다음부터 가져온다.
     *
     * @param forMe {@code true}면 내 급수로 갈 수 있는 글만, {@code false}면 그 나머지만. {@code null}이면 가리지 않는다
     */
    public List<Meetup> find(
            MeetupSearchConditions conditions, Instant now, Boolean forMe, MeetupCursor cursor, int limit) {
        CriteriaBuilder builder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Meetup> query = builder.createQuery(Meetup.class);
        Root<Meetup> meetup = query.from(Meetup.class);

        List<Predicate> predicates = basePredicates(builder, query, meetup, conditions, now);
        if (forMe != null) {
            Predicate forMePredicate = forMePredicate(builder, query, meetup, conditions.viewer());
            predicates.add(forMe ? forMePredicate : builder.not(forMePredicate));
        }
        if (cursor != null) {
            predicates.add(afterCursor(builder, meetup, cursor));
        }

        query.where(predicates.toArray(Predicate[]::new))
                .orderBy(builder.asc(meetup.get("startAt")), builder.asc(meetup.get("id")));
        return entityManager
                .createQuery(query)
                .setMaxResults(limit)
                .getResultList();
    }

    /**
     * 날짜별 글 수 (달력의 점).
     *
     * <p>날짜 경계가 한국 시간이라 데이터베이스에서 묶지 않고 시작 시각만 읽어 와 센다. 기간을 92일로 제한하므로 읽어 오는 양이 많지 않다.
     */
    public List<DateCount> countByDate(MeetupSearchConditions conditions, Instant now, Boolean forMe) {
        CriteriaBuilder builder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Instant> query = builder.createQuery(Instant.class);
        Root<Meetup> meetup = query.from(Meetup.class);

        List<Predicate> predicates = basePredicates(builder, query, meetup, conditions, now);
        if (forMe != null) {
            Predicate forMePredicate = forMePredicate(builder, query, meetup, conditions.viewer());
            predicates.add(forMe ? forMePredicate : builder.not(forMePredicate));
        }
        query.select(meetup.get("startAt")).where(predicates.toArray(Predicate[]::new));

        return toDateCounts(entityManager.createQuery(query).getResultList());
    }

    private List<DateCount> toDateCounts(List<Instant> startTimes) {
        java.util.Map<LocalDate, Integer> counts = new java.util.TreeMap<>();
        for (Instant startAt : startTimes) {
            counts.merge(Kst.dateOf(startAt), 1, Integer::sum);
        }
        return counts.entrySet().stream()
                .map(entry -> new DateCount(entry.getKey(), entry.getValue()))
                .toList();
    }

    private List<Predicate> basePredicates(
            CriteriaBuilder builder,
            CriteriaQuery<?> query,
            Root<Meetup> meetup,
            MeetupSearchConditions conditions,
            Instant now) {
        List<Predicate> predicates = new ArrayList<>();

        // 모집 중인 글만. 시작 시각이 지난 글은 자동 마감 배치가 돌기 전이라도 빼야 한다(B6, D32).
        predicates.add(builder.equal(meetup.get("status"), MeetupStatus.OPEN));
        predicates.add(builder.greaterThan(meetup.get("startAt"), now));

        predicates.add(builder.greaterThanOrEqualTo(
                meetup.get("startAt"), Kst.startOfDay(conditions.from())));
        predicates.add(builder.lessThan(meetup.get("startAt"), Kst.endOfDayExclusive(conditions.to())));

        if (conditions.areas() != null && !conditions.areas().isEmpty()) {
            predicates.add(meetup.get("area").in(conditions.areas()));
        }
        if (conditions.type() != null) {
            predicates.add(builder.equal(meetup.get("type"), conditions.type()));
        }
        if (conditions.skillLevels() != null && !conditions.skillLevels().isEmpty()) {
            List<Predicate> levelPredicates = conditions.skillLevels().stream()
                    .map(level -> slotExists(builder, query, meetup, level, false))
                    .toList();
            predicates.add(builder.or(levelPredicates.toArray(Predicate[]::new)));
        }
        if (conditions.beginnerWelcome()) {
            predicates.add(slotExists(builder, query, meetup, SkillLevel.BEGINNER, true));
        }
        return predicates;
    }

    /**
     * 이 급수가 드는 구간이 있는지.
     *
     * @param withSeatsLeft 자리가 남은 구간만 볼지. 급수 필터는 자리가 찬 구간도 포함하고(D34) `초보 환영`은 남은 자리만 본다(D22)
     */
    private Predicate slotExists(
            CriteriaBuilder builder,
            CriteriaQuery<?> query,
            Root<Meetup> meetup,
            SkillLevel level,
            boolean withSeatsLeft) {
        Subquery<Long> subquery = query.subquery(Long.class);
        Root<MeetupSlot> slot = subquery.from(MeetupSlot.class);
        List<Predicate> predicates = new ArrayList<>();
        predicates.add(builder.equal(slot.get("meetup"), meetup));
        predicates.add(builder.lessThanOrEqualTo(slot.get("minLevelOrder"), level.order()));
        predicates.add(builder.greaterThanOrEqualTo(slot.get("maxLevelOrder"), level.order()));
        if (withSeatsLeft) {
            predicates.add(seatsLeft(builder, query, slot));
        }
        subquery.select(builder.literal(1L)).where(predicates.toArray(Predicate[]::new));
        return builder.exists(subquery);
    }

    /**
     * 자리가 남은 구간인지.
     *
     * <p>참가 중인 인원을 세서 정원과 견준다. 세어 둔 칸을 두지 않기 때문에(데이터 모델) 여기서 센다.
     */
    private Predicate seatsLeft(CriteriaBuilder builder, CriteriaQuery<?> query, Root<MeetupSlot> slot) {
        Subquery<Long> taken = query.subquery(Long.class);
        Root<Participant> participant = taken.from(Participant.class);
        taken.select(builder.count(participant))
                .where(
                        builder.equal(participant.get("slot"), slot),
                        builder.equal(participant.get("status"), ParticipationStatus.JOINED));
        return builder.greaterThan(slot.get("capacity").as(Long.class), taken);
    }

    /**
     * 내 급수로 갈 수 있는 글인지 (D23).
     *
     * <p>네 가지를 모두 본다: 내 급수가 드는 구간이 있고, 자리가 남았고, 성별 조건이 맞고, 내가 올린 글이 아니다.
     */
    private Predicate forMePredicate(
            CriteriaBuilder builder, CriteriaQuery<?> query, Root<Meetup> meetup, MeetupViewer viewer) {
        List<Predicate> predicates = new ArrayList<>();
        predicates.add(slotExists(builder, query, meetup, viewer.skillLevel(), true));
        predicates.add(builder.notEqual(meetup.get("hostId"), viewer.memberId()));

        GenderCondition acceptable = viewer.acceptableGenderCondition();
        if (acceptable == null) {
            predicates.add(builder.equal(meetup.get("genderCondition"), GenderCondition.ANY));
        } else {
            predicates.add(meetup.get("genderCondition").in(GenderCondition.ANY, acceptable));
        }
        return builder.and(predicates.toArray(Predicate[]::new));
    }

    /** 자리표 다음 글만. 시작 시각이 같으면 번호로 가른다. */
    private Predicate afterCursor(CriteriaBuilder builder, Root<Meetup> meetup, MeetupCursor cursor) {
        return builder.or(
                builder.greaterThan(meetup.get("startAt"), cursor.startAt()),
                builder.and(
                        builder.equal(meetup.get("startAt"), cursor.startAt()),
                        builder.greaterThan(meetup.get("id"), cursor.id())));
    }

    /** 날짜 하나와 그날의 글 수. */
    public record DateCount(LocalDate date, int count) {}
}
