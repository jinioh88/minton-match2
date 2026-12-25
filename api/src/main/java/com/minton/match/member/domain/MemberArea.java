package com.minton.match.member.domain;

import com.minton.match.common.reference.Area;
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

/** 회원의 선호 동네. 회원당 1~3개다(A2). */
@Entity
@Table(
        name = "member_area",
        uniqueConstraints = @UniqueConstraint(name = "uk_member_area", columnNames = {"member_id", "area"}))
public class MemberArea {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(name = "area", nullable = false, length = 30)
    private Area area;

    protected MemberArea() {}

    MemberArea(Member member, Area area) {
        this.member = member;
        this.area = area;
    }

    public Long id() {
        return id;
    }

    public Area area() {
        return area;
    }
}
