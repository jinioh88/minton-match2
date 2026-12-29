package com.minton.match.member.domain;

import com.minton.match.common.domain.Gender;
import com.minton.match.common.domain.SkillLevel;
import com.minton.match.common.reference.Area;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 회원.
 *
 * <p>약관에 동의하면 {@link MemberStatus#PROFILE_REQUIRED} 상태로 만들어지고, 프로필을 모두 입력하면 {@link
 * MemberStatus#ACTIVE}가 된다.
 */
@Entity
@Table(
        name = "member",
        uniqueConstraints = @UniqueConstraint(name = "uk_member_nickname", columnNames = "nickname"))
public class Member {

    /** 선호 동네는 1~3곳이다(A2). */
    public static final int MIN_AREAS = 1;

    public static final int MAX_AREAS = 3;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MemberStatus status;

    @Column(length = 12)
    private String nickname;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Gender gender;

    @Enumerated(EnumType.STRING)
    @Column(name = "skill_level", length = 10)
    private SkillLevel skillLevel;

    /** 급수를 마지막으로 바꾼 시각. 주최자가 신청자를 볼 때 함께 본다(A7). */
    @Column(name = "skill_level_updated_at")
    private Instant skillLevelUpdatedAt;

    @OneToMany(mappedBy = "member", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MemberArea> areas = new ArrayList<>();

    @Column(name = "career_months")
    private Integer careerMonths;

    @Column(name = "lesson_months")
    private Integer lessonMonths;

    @Column(length = 300)
    private String introduction;

    /** 만 14세 이상임을 확인한 시각(P5). */
    @Column(name = "age_confirmed_at", nullable = false)
    private Instant ageConfirmedAt;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    protected Member() {}

    private Member(Instant ageConfirmedAt, Instant joinedAt) {
        this.status = MemberStatus.PROFILE_REQUIRED;
        this.ageConfirmedAt = ageConfirmedAt;
        this.joinedAt = joinedAt;
    }

    /** 약관 동의를 마친 직후의 회원. 프로필은 아직 비어 있다. */
    public static Member signUp(Instant now) {
        return new Member(now, now);
    }

    /**
     * 프로필을 처음 입력해 가입을 끝낸다.
     *
     * @throws IllegalStateException 이미 프로필을 입력했을 때
     */
    public void completeProfile(
            String nickname,
            Gender gender,
            SkillLevel skillLevel,
            Collection<Area> areas,
            Integer careerMonths,
            Integer lessonMonths,
            String introduction) {
        if (status == MemberStatus.ACTIVE) {
            throw new IllegalStateException("이미 프로필을 입력한 회원이다");
        }
        this.nickname = nickname;
        this.gender = gender;
        this.skillLevel = skillLevel;
        replaceAreas(areas);
        this.careerMonths = careerMonths;
        this.lessonMonths = lessonMonths;
        this.introduction = introduction;
        this.status = MemberStatus.ACTIVE;
    }

    public void changeNickname(String nickname) {
        this.nickname = nickname;
    }

    public void changeGender(Gender gender) {
        this.gender = gender;
    }

    /** 급수를 바꾸면 바꾼 시각을 남긴다(A7). 같은 급수로 바꾸면 시각을 건드리지 않는다. */
    public void changeSkillLevel(SkillLevel skillLevel, Instant now) {
        if (this.skillLevel == skillLevel) {
            return;
        }
        this.skillLevel = skillLevel;
        this.skillLevelUpdatedAt = now;
    }

    public void changeAreas(Collection<Area> areas) {
        replaceAreas(areas);
    }

    public void changeCareerMonths(Integer careerMonths) {
        this.careerMonths = careerMonths;
    }

    public void changeLessonMonths(Integer lessonMonths) {
        this.lessonMonths = lessonMonths;
    }

    public void changeIntroduction(String introduction) {
        this.introduction = introduction;
    }

    /**
     * 선호 동네를 주어진 것으로 맞춘다.
     *
     * <p>통째로 비우고 다시 넣으면 안 된다. Hibernate가 추가를 삭제보다 먼저 실행해서, 그대로 두는 동네가 있으면 유니크 제약에 걸린다. 빠진 것만
     * 빼고 새로 생긴 것만 더한다.
     */
    private void replaceAreas(Collection<Area> newAreas) {
        Set<Area> unique = new LinkedHashSet<>(newAreas);
        if (unique.size() < MIN_AREAS || unique.size() > MAX_AREAS) {
            throw new IllegalArgumentException("선호 동네는 1~3곳이다: " + unique.size());
        }
        this.areas.removeIf(memberArea -> !unique.contains(memberArea.area()));
        Set<Area> kept = this.areas.stream().map(MemberArea::area).collect(Collectors.toSet());
        unique.stream().filter(area -> !kept.contains(area)).forEach(area -> this.areas.add(new MemberArea(this, area)));
    }

    public Long id() {
        return id;
    }

    public MemberStatus status() {
        return status;
    }

    public String nickname() {
        return nickname;
    }

    public Gender gender() {
        return gender;
    }

    public SkillLevel skillLevel() {
        return skillLevel;
    }

    public Instant skillLevelUpdatedAt() {
        return skillLevelUpdatedAt;
    }

    public List<Area> areaList() {
        return areas.stream().map(MemberArea::area).toList();
    }

    public Integer careerMonths() {
        return careerMonths;
    }

    public Integer lessonMonths() {
        return lessonMonths;
    }

    public String introduction() {
        return introduction;
    }

    public Instant ageConfirmedAt() {
        return ageConfirmedAt;
    }

    public Instant joinedAt() {
        return joinedAt;
    }
}
