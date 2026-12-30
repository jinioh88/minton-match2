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
 * <p>승인할 때 이 행을 잠근 뒤 인원을 센다(S08). 지금은 참가자가 없어 늘 0명이다.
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

    /**
     * 승인된 참가자 수.
     *
     * <p>신청과 승인은 S07, S08이라 지금은 늘 0이다. 그때 참가 기록을 세어 채운다. 따로 세어 둔 칸을 두지 않는 것은 데이터 모델의 결정이다.
     */
    public int takenCount() {
        return 0;
    }

    public int seatsLeft() {
        return capacity - takenCount();
    }
}
