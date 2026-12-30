package com.minton.match.meetup.domain;

import com.minton.match.common.domain.Gender;
import com.minton.match.common.domain.SkillLevel;
import com.minton.match.common.reference.Area;
import com.minton.match.member.domain.Member;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.hibernate.annotations.BatchSize;

/**
 * 모집 글 (S03).
 *
 * <p>구간은 글을 만들 때 한꺼번에 정한다. 나중에 더하거나 고치는 것은 S11이다.
 */
@Entity
@Table(
        name = "meetup",
        indexes = {
            @Index(name = "idx_meetup_find", columnList = "status, start_at"),
            @Index(name = "idx_meetup_host", columnList = "host_id, status")
        })
public class Meetup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "host_id", nullable = false)
    private Member host;

    /**
     * 주최자의 회원 번호를 읽기 전용으로 한 번 더 둔다.
     *
     * <p>목록에서 "내가 올린 글인가"를 가리는 데 쓴다. 지연 로딩 대리자에서 {@code host.id()}를 부르면 회원을 실제로 읽어 와, 카드
     * 스무 장이면 조회가 스무 번 더 나간다. 값은 같은 컬럼을 가리키며 쓰기는 관계 쪽에서만 한다.
     */
    @Column(name = "host_id", nullable = false, insertable = false, updatable = false)
    private Long hostId;

    /**
     * 글을 올릴 때의 주최자 급수.
     *
     * <p>급수 구성에 주최자를 넣기 때문에(D29) 그때의 급수를 함께 남긴다. 신청과 참가에 그때의 급수를 남기는 것과 같은 이유다. 주최자가 나중에 급수를
     * 바꿔도 지난 글의 구성이 달라지지 않는다.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "host_skill_level", nullable = false, length = 10)
    private SkillLevel hostSkillLevel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MeetupType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MeetupStatus status;

    @Column(name = "start_at", nullable = false)
    private Instant startAt;

    @Column(name = "end_at", nullable = false)
    private Instant endAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Area area;

    @Column(name = "place_name", nullable = false, length = 30)
    private String placeName;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender_condition", nullable = false, length = 20)
    private GenderCondition genderCondition;

    /** 경기 종류는 여러 개를 고를 수 있어(D25) 칸 하나가 아니라 별도 테이블에 둔다. */
    @BatchSize(size = 50)
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "meetup_match_type",
            joinColumns = @JoinColumn(name = "meetup_id", nullable = false))
    @Enumerated(EnumType.STRING)
    @Column(name = "match_type", nullable = false, length = 20)
    private Set<MatchType> matchTypes = EnumSet.noneOf(MatchType.class);

    /** 참가비(원). {@code 0}은 무료, {@code null}은 주최자가 적지 않은 것이다(D21). */
    @Column(name = "fee_won")
    private Integer feeWon;

    @Column(length = 500)
    private String description;

    /** 카드 스무 장을 보여줄 때 구간을 글마다 한 번씩 읽지 않도록 묶어서 읽는다. */
    @BatchSize(size = 50)
    @OneToMany(mappedBy = "meetup", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MeetupSlot> slots = new ArrayList<>();

    @BatchSize(size = 50)
    @OneToMany(mappedBy = "meetup", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ReservedCount> reservedCounts = new ArrayList<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Meetup() {}

    private Meetup(
            Member host,
            MeetupType type,
            Instant startAt,
            Instant endAt,
            Area area,
            String placeName,
            GenderCondition genderCondition,
            Set<MatchType> matchTypes,
            Integer feeWon,
            String description,
            Instant createdAt) {
        this.host = host;
        this.hostId = host.id();
        this.hostSkillLevel = host.skillLevel();
        this.type = type;
        this.status = MeetupStatus.OPEN;
        this.startAt = startAt;
        this.endAt = endAt;
        this.area = area;
        this.placeName = placeName;
        this.genderCondition = genderCondition;
        this.matchTypes = matchTypes.isEmpty() ? EnumSet.noneOf(MatchType.class) : EnumSet.copyOf(matchTypes);
        this.feeWon = feeWon;
        this.description = description;
        this.createdAt = createdAt;
    }

    /** 모집 중인 글을 만든다. 구간은 {@link #addSlot}으로 더한다. */
    public static Meetup open(
            Member host,
            MeetupType type,
            Instant startAt,
            Instant endAt,
            Area area,
            String placeName,
            GenderCondition genderCondition,
            Set<MatchType> matchTypes,
            Integer feeWon,
            String description,
            Instant createdAt) {
        return new Meetup(
                host,
                type,
                startAt,
                endAt,
                area,
                placeName,
                genderCondition,
                matchTypes,
                feeWon,
                description,
                createdAt);
    }

    /**
     * 급수 구간을 더한다.
     *
     * @throws IllegalArgumentException 이미 있는 구간과 급수가 겹칠 때
     */
    public MeetupSlot addSlot(SkillLevel minSkillLevel, SkillLevel maxSkillLevel, int capacity) {
        MeetupSlot slot = new MeetupSlot(this, minSkillLevel, maxSkillLevel, capacity);
        for (MeetupSlot existing : slots) {
            if (existing.overlaps(slot)) {
                throw new IllegalArgumentException(
                        "급수 구간이 겹친다: " + existing.label() + ", " + slot.label());
            }
        }
        slots.add(slot);
        // 시안의 카드처럼 높은 급수 구간을 먼저 보여준다
        slots.sort(Comparator.comparingInt((MeetupSlot each) -> each.minSkillLevel().order())
                .reversed());
        return slot;
    }

    /** 이미 확보한 인원을 더한다. 같은 급수를 두 번 넣을 수 없다. */
    public void addReservedCount(SkillLevel skillLevel, int headCount) {
        boolean duplicated = reservedCounts.stream().anyMatch(each -> each.skillLevel() == skillLevel);
        if (duplicated) {
            throw new IllegalArgumentException("같은 급수를 두 번 넣었다: " + skillLevel);
        }
        reservedCounts.add(new ReservedCount(this, skillLevel, headCount));
    }

    /** 시작 시각이 지나 자동으로 마감한다(B6, D32). 이미 마감이거나 취소된 글은 그대로 둔다. */
    public boolean closeIfStarted(Instant now) {
        if (status.isOpen() && !now.isBefore(startAt)) {
            status = MeetupStatus.CLOSED;
            return true;
        }
        return false;
    }

    /**
     * 급수별 인원수 (B9).
     *
     * <p>주최자와 확보한 인원을 합친다(D29). 승인된 참가자는 S08에서 더한다. 인원이 0인 급수는 넣지 않고, 시안의 {@code 모인 사람 B 1 · C
     * 3 · D 1}처럼 높은 급수부터 돌려준다.
     *
     * <p>취소된 글은 보여줄 구성이 없으므로 빈 목록이다(D31).
     */
    public Map<SkillLevel, Integer> composition() {
        if (status == MeetupStatus.CANCELED) {
            return Map.of();
        }
        Map<SkillLevel, Integer> counts = new LinkedHashMap<>();
        counts.put(hostSkillLevel, 1);
        for (ReservedCount reserved : reservedCounts) {
            counts.merge(reserved.skillLevel(), reserved.headCount(), Integer::sum);
        }
        Map<SkillLevel, Integer> ordered = new LinkedHashMap<>();
        List<SkillLevel> highestFirst = new ArrayList<>(List.of(SkillLevel.values()));
        java.util.Collections.reverse(highestFirst);
        for (SkillLevel level : highestFirst) {
            Integer count = counts.get(level);
            if (count != null && count > 0) {
                ordered.put(level, count);
            }
        }
        return ordered;
    }

    /** 이 급수가 들어갈 수 있는 구간. 없으면 비어 있다. */
    public java.util.Optional<MeetupSlot> slotFor(SkillLevel level) {
        return slots.stream().filter(slot -> slot.covers(level)).findFirst();
    }

    /** 초심을 받는 구간이 있는지. 자리가 찼어도 참이다(B7, D22). */
    public boolean isBeginnerWelcome() {
        return slots.stream().anyMatch(slot -> slot.covers(SkillLevel.BEGINNER));
    }

    /** 초심이 들어갈 수 있는 구간의 남은 자리 합계. 배지를 보일지는 이 값으로 정한다(D22). */
    public int beginnerSeatsLeft() {
        return slots.stream()
                .filter(slot -> slot.covers(SkillLevel.BEGINNER))
                .mapToInt(MeetupSlot::seatsLeft)
                .sum();
    }

    /** 이 회원이 신청할 자리가 있는지. 급수, 자리, 성별, 내 글 여부를 모두 본다(D23). */
    public boolean isForMember(Long memberId, SkillLevel skillLevel, Gender gender) {
        if (memberId == null || skillLevel == null || isHostedBy(memberId) || !status.isOpen()) {
            return false;
        }
        if (!genderCondition.matches(gender)) {
            return false;
        }
        return slotFor(skillLevel).map(slot -> slot.seatsLeft() > 0).orElse(false);
    }

    public boolean isHostedBy(Long memberId) {
        return memberId != null && memberId.equals(hostId);
    }

    public Long hostId() {
        return hostId;
    }

    public Long id() {
        return id;
    }

    public Member host() {
        return host;
    }

    public SkillLevel hostSkillLevel() {
        return hostSkillLevel;
    }

    public MeetupType type() {
        return type;
    }

    public MeetupStatus status() {
        return status;
    }

    public Instant startAt() {
        return startAt;
    }

    public Instant endAt() {
        return endAt;
    }

    public Area area() {
        return area;
    }

    public String placeName() {
        return placeName;
    }

    public GenderCondition genderCondition() {
        return genderCondition;
    }

    public Set<MatchType> matchTypes() {
        return matchTypes;
    }

    public Integer feeWon() {
        return feeWon;
    }

    public String description() {
        return description;
    }

    public List<MeetupSlot> slots() {
        return List.copyOf(slots);
    }

    public List<ReservedCount> reservedCounts() {
        return List.copyOf(reservedCounts);
    }

    public Instant createdAt() {
        return createdAt;
    }
}
