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
import jakarta.persistence.UniqueConstraint;

/**
 * 주최자가 이미 확보한 인원 (B9).
 *
 * <p>급수 구성에만 쓰고 <b>구간 정원에는 넣지 않는다.</b> 구간 밖의 급수도 넣을 수 있다. 이미 온 사람이 모집하는 구간과 다른 급수일 수 있기 때문이다.
 */
@Entity
@Table(
        name = "reserved_count",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_reserved_count",
                        columnNames = {"meetup_id", "skill_level"}))
public class ReservedCount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meetup_id", nullable = false)
    private Meetup meetup;

    @Enumerated(EnumType.STRING)
    @Column(name = "skill_level", nullable = false, length = 10)
    private SkillLevel skillLevel;

    @Column(name = "head_count", nullable = false)
    private int headCount;

    protected ReservedCount() {}

    ReservedCount(Meetup meetup, SkillLevel skillLevel, int headCount) {
        this.meetup = meetup;
        this.skillLevel = skillLevel;
        this.headCount = headCount;
    }

    public SkillLevel skillLevel() {
        return skillLevel;
    }

    public int headCount() {
        return headCount;
    }
}
