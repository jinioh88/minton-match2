package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.common.domain.Gender;
import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.domain.Application;
import com.minton.match.meetup.domain.ApplicationStatus;
import com.minton.match.meetup.service.MeetupView;
import com.minton.match.meetup.service.MemberStats;
import com.minton.match.member.domain.Member;
import java.time.Instant;

/**
 * 주최자가 보는 신청자 (C7, A12).
 *
 * <p>승인을 판단할 수 있는 값만 담는다. <b>연락처처럼 개인을 특정할 수 있는 값은 넣지 않는다.</b>
 *
 * @param appliedSkillLevel 신청할 때의 급수. 구간은 이 급수로 정해졌다
 * @param currentSkillLevel 지금의 급수. 신청한 뒤에 바꿨으면 다르다 (D51)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApplicantResponse(
        Long applicationId,
        ApplicationStatus status,
        String nickname,
        Gender gender,
        SkillLevel appliedSkillLevel,
        SkillLevel currentSkillLevel,
        Instant skillLevelUpdatedAt,
        MeetupSlotResponse slot,
        String message,
        Instant appliedAt,
        Integer careerMonths,
        Integer lessonMonths,
        String introduction,
        MemberStatsResponse stats) {

    public static ApplicantResponse of(Application application, MemberStats stats, MeetupView view) {
        Member member = application.member();
        return new ApplicantResponse(
                application.id(),
                application.status(),
                member.nickname(),
                member.gender(),
                application.appliedSkillLevel(),
                member.skillLevel(),
                member.skillLevelUpdatedAt(),
                MeetupSlotResponse.ofCounts(view, application.slot()),
                application.message(),
                application.appliedAt(),
                member.careerMonths(),
                member.lessonMonths(),
                member.introduction(),
                MemberStatsResponse.of(stats));
    }
}
