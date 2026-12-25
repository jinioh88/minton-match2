package com.minton.match.member.web.dto;

import com.minton.match.auth.domain.SocialProvider;
import com.minton.match.common.domain.Gender;
import com.minton.match.common.domain.SkillLevel;
import com.minton.match.member.domain.Member;
import com.minton.match.member.domain.MemberStatus;
import java.time.Instant;
import java.util.List;

/**
 * 내 프로필.
 *
 * @param skillLevelSelfReported 급수는 본인이 신고한 값이다(A3). 늘 {@code true}
 * @param skillLevelUpdatedAt 급수를 마지막으로 바꾼 시각(A7). 한 번도 바꾸지 않았으면 {@code null}
 * @param areas 선호 동네. 코드 순서로 돌려준다
 */
public record MyProfileResponse(
        Long memberId,
        MemberStatus status,
        String nickname,
        Gender gender,
        SkillLevel skillLevel,
        boolean skillLevelSelfReported,
        Instant skillLevelUpdatedAt,
        List<AreaResponse> areas,
        Integer careerMonths,
        Integer lessonMonths,
        String introduction,
        Instant joinedAt,
        List<SocialProvider> linkedProviders) {

    public static MyProfileResponse of(Member member, List<SocialProvider> linkedProviders) {
        return new MyProfileResponse(
                member.id(),
                member.status(),
                member.nickname(),
                member.gender(),
                member.skillLevel(),
                true,
                member.skillLevelUpdatedAt(),
                member.areaList().stream()
                        .sorted(java.util.Comparator.comparing(com.minton.match.common.reference.Area::code))
                        .map(AreaResponse::from)
                        .toList(),
                member.careerMonths(),
                member.lessonMonths(),
                member.introduction(),
                member.joinedAt(),
                linkedProviders);
    }
}
