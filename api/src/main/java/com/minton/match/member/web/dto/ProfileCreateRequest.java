package com.minton.match.member.web.dto;

import com.minton.match.common.domain.Gender;
import com.minton.match.common.domain.SkillLevel;
import com.minton.match.member.service.ProfileCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 프로필 입력 (가입 마무리). 필수 항목이 모두 있어야 한다(S02).
 *
 * <p>{@code optionalInfoConsent}는 선택이다. 구력, 레슨 기간, 소개를 적을 때만 있어야 한다.
 */
public record ProfileCreateRequest(
        @NotNull(message = "닉네임을 적어 주세요") @Size(min = 2, max = 12, message = "닉네임은 2~12자로 적어 주세요")
                String nickname,
        @NotNull(message = "성별을 골라 주세요") Gender gender,
        @NotNull(message = "급수를 골라 주세요") SkillLevel skillLevel,
        @NotEmpty(message = "동네를 1곳 이상 골라 주세요") @Size(min = 1, max = 3, message = "동네는 3곳까지 고를 수 있어요")
                List<String> areaCodes,
        @Min(value = 0, message = "구력을 다시 확인해 주세요") @Max(value = 720, message = "구력을 다시 확인해 주세요")
                Integer careerMonths,
        @Min(value = 0, message = "레슨 기간을 다시 확인해 주세요")
                @Max(value = 720, message = "레슨 기간을 다시 확인해 주세요")
                Integer lessonMonths,
        @Size(max = 300, message = "소개는 300자까지 쓸 수 있어요") String introduction,
        @Valid OptionalInfoConsentRequest optionalInfoConsent) {

    public ProfileCommand toCommand() {
        return new ProfileCommand(
                nickname,
                gender,
                skillLevel,
                areaCodes,
                careerMonths,
                lessonMonths,
                introduction,
                optionalInfoConsent == null ? null : optionalInfoConsent.version());
    }
}
