package com.minton.match.member.web.dto;

import com.minton.match.auth.domain.SocialProvider;
import com.minton.match.auth.domain.TermsAgreement;
import com.minton.match.common.domain.Gender;
import com.minton.match.common.domain.SkillLevel;
import com.minton.match.member.domain.Member;
import com.minton.match.member.domain.MemberStatus;
import java.time.Instant;
import java.util.List;

/**
 * 내 프로필.
 *
 * @param optionalInfoConsent 선택 정보에 동의한 기록(L10). 동의한 적이 없으면 {@code null}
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
        List<SocialProvider> linkedProviders,
        OptionalInfoConsentResponse optionalInfoConsent) {

    /**
     * 선택 정보 동의 기록.
     *
     * @param version 동의한 안내문의 시행일
     * @param agreedAt 동의한 시각
     */
    public record OptionalInfoConsentResponse(String version, Instant agreedAt) {

        static OptionalInfoConsentResponse from(TermsAgreement agreement) {
            return new OptionalInfoConsentResponse(agreement.version(), agreement.agreedAt());
        }
    }

    public static MyProfileResponse of(
            Member member,
            List<SocialProvider> linkedProviders,
            java.util.Optional<TermsAgreement> optionalInfoConsent) {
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
                linkedProviders,
                optionalInfoConsent.map(OptionalInfoConsentResponse::from).orElse(null));
    }
}
