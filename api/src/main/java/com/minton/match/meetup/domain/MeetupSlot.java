package com.minton.match.meetup.domain;

import com.minton.match.common.domain.SkillLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * 급수 구간. 이 구간에서 몇 명을 모으는지 담는다(B1).
 *
 * <p>같은 글에서 구간끼리 급수가 겹치지 않는다. 부분 유니크 인덱스나 구간 겹침 제약은 MySQL에 없고 {@code ddl-auto}로도 만들 수 없으므로 글을
 * 만들 때 애플리케이션에서 막는다.
 *
 * <p>인원을 셀 때 잠그는 것은 이 행이 아니라 <b>모집 글 행</b>이다(ADR 0004). 구간만 잠그면 인원을 세는 사이에 주최자가 글을 취소해
 * 취소된 글에 참가자가 생긴다.
 *
 * <p>구간은 글을 고칠 때 지울 수 있지만(S11, D57), 거절·취소·만료된 신청이 그 구간을 가리키고 있으면 <b>행을 지우지 않고 감춘다</b>.
 * 감춘 구간은 조회와 새 신청에서 빠지고 지난 기록만 계속 가리킨다.
 */
@Entity
@Table(name = "meetup_slot")
public class MeetupSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meetup_id", nullable = false)
    private Meetup meetup;

    @Enumerated(EnumType.STRING)
    @Column(name = "min_skill_level", nullable = false, length = 10)
    private SkillLevel minSkillLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "max_skill_level", nullable = false, length = 10)
    private SkillLevel maxSkillLevel;

    /**
     * 급수의 순서(1~6)를 함께 둔다.
     *
     * <p>급수는 읽기 쉽도록 이름으로 저장하는데, 이름으로는 "이 급수가 구간에 드는가"를 데이터베이스에서 비교할 수 없다. 찾기에서 구간을 범위로
     * 걸러야 하므로 순서를 숫자로 함께 남긴다. 둘은 늘 같은 급수를 가리킨다.
     */
    @Column(name = "min_level_order", nullable = false)
    private int minLevelOrder;

    @Column(name = "max_level_order", nullable = false)
    private int maxLevelOrder;

    @Column(nullable = false)
    private int capacity;

    /**
     * 감춘 구간인지 (S11, D57).
     *
     * <p>주최자가 지웠지만 지난 기록이 가리키고 있어 행을 남겨 둔 구간이다. 조회와 새 신청에서는 없는 것처럼 다룬다.
     */
    @Column(nullable = false)
    private boolean hidden;

    /**
     * 자리가 찼다가 다시 열린 횟수 (N13).
     *
     * <p>빈자리 알림을 <b>다시 보낼 때</b>를 가리는 값이다. 중복 방지 값이 {@code 구간:세대}라,
     * 자리가 계속 남아 있던 글은 세대가 그대로여서 다시 가지 않고, 찼다가 열린 글은 세대가 올라 다시 간다.
     *
     * <p>글이 아니라 <b>구간</b>마다 세는 이유는, "갈 수 있는 자리"가 내 급수가 드는 구간의 자리이기
     * 때문이다. {@code B~C}가 찼어도 {@code D~초심}이 비어 있으면 B 급수인 사람에게는 자리가 없다.
     */
    @Column(name = "open_generation", nullable = false)
    private int openGeneration;

    protected MeetupSlot() {}

    MeetupSlot(Meetup meetup, SkillLevel minSkillLevel, SkillLevel maxSkillLevel, int capacity) {
        if (minSkillLevel.order() > maxSkillLevel.order()) {
            throw new IllegalArgumentException("구간의 급수 순서가 뒤집혔다: " + minSkillLevel + "~" + maxSkillLevel);
        }
        this.meetup = meetup;
        this.minSkillLevel = minSkillLevel;
        this.maxSkillLevel = maxSkillLevel;
        this.minLevelOrder = minSkillLevel.order();
        this.maxLevelOrder = maxSkillLevel.order();
        this.capacity = capacity;
    }

    /**
     * 급수 범위와 인원을 고친다 (S11).
     *
     * <p>구간을 지우고 새로 만들지 않고 같은 행을 고치는 이유는, <b>신청과 참가가 이 구간을 가리키고 있어서다</b>(app R10 ③).
     * 번호가 유지되어야 화면도 가리키던 구간을 잃지 않는다.
     */
    void changeTo(SkillLevel minSkillLevel, SkillLevel maxSkillLevel, int capacity) {
        if (minSkillLevel.order() > maxSkillLevel.order()) {
            throw new IllegalArgumentException("구간의 급수 순서가 뒤집혔다: " + minSkillLevel + "~" + maxSkillLevel);
        }
        this.minSkillLevel = minSkillLevel;
        this.maxSkillLevel = maxSkillLevel;
        this.minLevelOrder = minSkillLevel.order();
        this.maxLevelOrder = maxSkillLevel.order();
        this.capacity = capacity;
    }

    /**
     * 찼던 자리가 다시 열렸다 (N13). 세대를 하나 올린다.
     *
     * <p>부르는 쪽이 <b>정말 0에서 1 이상이 됐는지</b> 보고 부른다. 자리가 계속 남아 있었는데 올리면 같은
     * 자리를 반복해서 알리게 된다.
     */
    public void markReopened() {
        openGeneration++;
    }

    public int openGeneration() {
        return openGeneration;
    }

    /** 지난 기록이 가리키고 있어 지우지 못하는 구간을 감춘다 (D57). */
    void hide() {
        this.hidden = true;
    }

    public boolean isHidden() {
        return hidden;
    }

    /** 급수 범위와 인원이 같은지. 같은 내용 다시 저장하기에서 {@code slotId}를 빼고 견줄 때 쓴다 (app R13 ③). */
    public boolean sameShapeAs(SkillLevel minSkillLevel, SkillLevel maxSkillLevel, int capacity) {
        return this.minSkillLevel == minSkillLevel
                && this.maxSkillLevel == maxSkillLevel
                && this.capacity == capacity;
    }

    /** 이 급수가 구간에 드는지. */
    public boolean covers(SkillLevel level) {
        return level != null && level.isAtLeast(minSkillLevel) && level.isAtMost(maxSkillLevel);
    }

    /** 다른 구간과 급수가 겹치는지. */
    public boolean overlaps(MeetupSlot other) {
        return minSkillLevel.order() <= other.maxSkillLevel.order()
                && other.minSkillLevel.order() <= maxSkillLevel.order();
    }

    /**
     * 화면에 쓰는 이름. 한 급수만 받으면 급수 하나만 나온다.
     *
     * <p>시안의 카드처럼 <b>높은 급수부터</b> 적는다: {@code B~C}, {@code D~초심}.
     */
    public String label() {
        return minSkillLevel == maxSkillLevel
                ? minSkillLevel.label()
                : maxSkillLevel.label() + "~" + minSkillLevel.label();
    }

    public Long id() {
        return id;
    }

    public SkillLevel minSkillLevel() {
        return minSkillLevel;
    }

    public SkillLevel maxSkillLevel() {
        return maxSkillLevel;
    }

    public int capacity() {
        return capacity;
    }

    // 참가 인원과 남은 자리는 여기서 계산하지 않는다. 참가 기록을 세어야 알 수 있어
    // MeetupView가 들고 있다. 따로 세어 둔 칸을 두지 않는 것은 데이터 모델의 결정이다.
}
