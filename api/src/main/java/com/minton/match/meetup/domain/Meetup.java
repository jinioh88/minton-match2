package com.minton.match.meetup.domain;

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

    /**
     * 내용을 고칠 때마다 하나씩 오르는 수 (S11).
     *
     * <p>두 군데에 쓴다. <b>다른 기기에서 먼저 고친 글을 모르고 덮어쓰지 않게 하고</b>(web R9 ⑥), 글 변경 알림의 중복 방지 값에 들어가
     * 같은 변경을 두 번 알리지 않게 한다.
     *
     * <p>JPA의 {@code @Version}을 쓰지 않는 이유는, 쓰기가 이미 모집 글 행을 잠그고 시작하기 때문이다(ADR 0004). 잠근 뒤에 값을
     * 견주면 한쪽만 지나가므로 낙관적 잠금이 따로 필요 없고, 충돌을 예외가 아니라 <b>지금 상세를 담은 409</b>로 돌려줄 수 있다.
     *
     * <p>마감과 취소는 내용을 고치는 것이 아니므로 올리지 않는다.
     */
    @Column(nullable = false)
    private int version;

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
            if (!existing.isHidden() && existing.overlaps(slot)) {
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

    /**
     * 시작 시각이 지났는지.
     *
     * <p>자동 마감 배치는 1분마다 돌기 때문에 <b>상태가 아직 {@code OPEN}이어도 시작했을 수 있다.</b> 신청과 승인, 취소는
     * 상태가 아니라 이 값으로 판단해야 시작한 모임에 참가자가 생기지 않는다 (D50).
     */
    public boolean hasStarted(Instant now) {
        return !now.isBefore(startAt);
    }

    /** 종료 시각이 지났는지. 내 모임의 예정과 지난 모임을 가르는 기준이다 (D52). */
    public boolean hasFinished(Instant now) {
        return !now.isBefore(endAt);
    }

    /**
     * 내용을 고칠 수 있는 상태인지 (N1).
     *
     * <p>마감한 글도 고칠 수 있다 — 마감은 새 신청을 받지 않는 것이고, <b>고쳐도 {@code OPEN}으로 돌아가지 않는다.</b> 취소한 글과
     * 시작한 글은 고칠 수 없다. 시작 여부를 상태가 아니라 시각으로 보는 이유는 {@link #hasStarted}에 있다.
     */
    public void checkEditable(Instant now) {
        if (status == MeetupStatus.CANCELED) {
            throw new IllegalStateException("취소된 글이다");
        }
        if (hasStarted(now)) {
            throw new IllegalStateException("이미 시작한 모임이다");
        }
    }

    /** 내용이 바뀌었을 때 판을 올린다. */
    public void bumpVersion() {
        version++;
    }

    /** 일시를 바꾼다 (S11). 값의 규칙은 {@code MeetupPolicy}가 먼저 본다. */
    public void changeSchedule(Instant startAt, Instant endAt) {
        this.startAt = startAt;
        this.endAt = endAt;
    }

    public void changePlace(Area area, String placeName) {
        this.area = area;
        this.placeName = placeName;
    }

    public void changeType(MeetupType type) {
        this.type = type;
    }

    public void changeGenderCondition(GenderCondition genderCondition) {
        this.genderCondition = genderCondition;
    }

    public void changeMatchTypes(Set<MatchType> matchTypes) {
        this.matchTypes =
                matchTypes == null || matchTypes.isEmpty() ? EnumSet.noneOf(MatchType.class) : EnumSet.copyOf(matchTypes);
    }

    public void changeFeeWon(Integer feeWon) {
        this.feeWon = feeWon;
    }

    public void changeDescription(String description) {
        this.description = description;
    }

    /**
     * 구간 하나를 고친다. 고친 뒤 남은 구간끼리 겹치면 되돌릴 수 없으므로 겹침은 부르는 쪽이 먼저 본다.
     */
    public void changeSlot(MeetupSlot slot, SkillLevel minSkillLevel, SkillLevel maxSkillLevel, int capacity) {
        slot.changeTo(minSkillLevel, maxSkillLevel, capacity);
        sortSlots();
    }

    /**
     * 구간을 없앤다 (D57).
     *
     * <p>지난 신청이나 참가가 가리키고 있으면 <b>행을 지우지 않고 감춘다.</b> 기록이 가리키는 곳을 잃지 않으면서 주최자는 구간을 없앨 수 있다.
     * 아무도 가리킨 적이 없으면 행째로 지운다.
     */
    public void removeSlot(MeetupSlot slot, boolean referenced) {
        if (referenced) {
            slot.hide();
            return;
        }
        slots.remove(slot);
    }

    /** 확보한 인원을 통째로 바꾼다 (S11). */
    public void replaceReservedCounts(List<ReservedCount> replacements) {
        reservedCounts.clear();
        reservedCounts.addAll(replacements);
    }

    /** 확보한 인원을 만든다. 통째로 바꿀 때 쓴다. */
    public ReservedCount newReservedCount(SkillLevel skillLevel, int headCount) {
        return new ReservedCount(this, skillLevel, headCount);
    }

    private void sortSlots() {
        // 시안의 카드처럼 높은 급수 구간을 먼저 보여준다
        slots.sort(Comparator.comparingInt((MeetupSlot each) -> each.minSkillLevel().order())
                .reversed());
    }

    /** 주최자가 마감한다 (S11). 되돌릴 수 없다. */
    public void close() {
        if (!status.isOpen()) {
            throw new IllegalStateException("모집 중인 글이 아니다: " + status);
        }
        status = MeetupStatus.CLOSED;
    }

    /** 주최자가 취소한다 (S11). 되돌릴 수 없다. */
    public void cancel() {
        if (status == MeetupStatus.CANCELED) {
            throw new IllegalStateException("이미 취소된 글이다");
        }
        status = MeetupStatus.CANCELED;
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
     * 글 자체가 아는 급수별 인원 (B9): 주최자(D29)와 확보한 인원.
     *
     * <p><b>승인된 참가자는 여기에 없다.</b> 참가는 글이 아니라 참가 기록에 있으므로
     * {@link com.minton.match.meetup.service.MeetupView#composition()}이 합쳐서 돌려준다.
     */
    public Map<SkillLevel, Integer> compositionWithoutParticipants() {
        Map<SkillLevel, Integer> counts = new LinkedHashMap<>();
        counts.put(hostSkillLevel, 1);
        for (ReservedCount reserved : reservedCounts) {
            counts.merge(reserved.skillLevel(), reserved.headCount(), Integer::sum);
        }
        return counts;
    }

    /** 이 급수가 들어갈 수 있는 구간. 없으면 비어 있다. 감춘 구간은 보지 않는다. */
    public java.util.Optional<MeetupSlot> slotFor(SkillLevel level) {
        return slots.stream()
                .filter(slot -> !slot.isHidden())
                .filter(slot -> slot.covers(level))
                .findFirst();
    }

    /** 초심을 받는 구간이 있는지. 자리가 찼어도 참이다(B7, D22). */
    public boolean isBeginnerWelcome() {
        return slots.stream()
                .filter(slot -> !slot.isHidden())
                .anyMatch(slot -> slot.covers(SkillLevel.BEGINNER));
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

    /**
     * 지금 쓰는 급수 구간. <b>감춘 구간은 빠지고 높은 급수부터 온다</b> (D57).
     *
     * <p>조회와 신청은 모두 이 값을 쓴다. 감춘 구간까지 봐야 하는 곳은 {@link #allSlots()}를 쓴다 — 지금은 글을 고칠 때뿐이다.
     *
     * <p><b>읽을 때 정렬하는 이유.</b> 글을 고치며 구간을 더하면 새 행이 뒤에 붙어, 다시 읽었을 때
     * 데이터베이스가 주는 차례가 급수 차례와 어긋난다. {@code B~A} 하나를 {@code A~A}와 {@code B~B}로
     * 쪼개면 새 {@code A~A}의 번호가 더 커서 {@code B}가 먼저 나왔다. 넣을 때만 정렬하면 그 차례는
     * 트랜잭션이 끝나면 사라진다 (2027-01-02에 테스트로 찾음).
     */
    public List<MeetupSlot> slots() {
        return slots.stream()
                .filter(slot -> !slot.isHidden())
                .sorted(Comparator.comparingInt((MeetupSlot each) -> each.minSkillLevel().order())
                        .reversed())
                .toList();
    }

    /** 감춘 구간까지. 글을 고칠 때 번호로 찾으려면 필요하다. */
    public List<MeetupSlot> allSlots() {
        return List.copyOf(slots);
    }

    public List<ReservedCount> reservedCounts() {
        return List.copyOf(reservedCounts);
    }

    public Instant createdAt() {
        return createdAt;
    }

    public int version() {
        return version;
    }
}
