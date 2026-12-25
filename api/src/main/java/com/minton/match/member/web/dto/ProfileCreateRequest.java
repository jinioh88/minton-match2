package com.minton.match.member.web.dto;

import com.minton.match.common.domain.Gender;
import com.minton.match.common.domain.SkillLevel;
import com.minton.match.member.service.ProfileCommand;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** 프로필 입력 (가입 마무리). 필수 항목이 모두 있어야 한다(S02). */
public record ProfileCreateRequest(
        @NotNull @Size(min = 2, max = 12) String nickname,
        @NotNull Gender gender,
        @NotNull SkillLevel skillLevel,
        @NotEmpty @Size(min = 1, max = 3) List<String> areaCodes,
        @Min(0) @Max(720) Integer careerMonths,
        @Min(0) @Max(720) Integer lessonMonths,
        @Size(max = 300) String introduction) {

    public ProfileCommand toCommand() {
        return new ProfileCommand(
                nickname, gender, skillLevel, areaCodes, careerMonths, lessonMonths, introduction);
    }
}
