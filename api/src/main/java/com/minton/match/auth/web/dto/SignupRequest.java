package com.minton.match.auth.web.dto;

import com.minton.match.auth.domain.TermsType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * @param signupToken 소셜 로그인에서 받은 가입 토큰
 * @param ageConfirmed 만 14세 이상임을 본인이 확인했는지(P5)
 * @param agreedTerms 동의한 약관. 필수 약관이 모두 있어야 한다. 비어 있으면 `TERMS_NOT_AGREED`
 */
public record SignupRequest(
        @NotBlank(message = "가입 정보가 없어요. 처음부터 다시 해 주세요") String signupToken,
        @NotNull(message = "만 14세 이상인지 확인해 주세요") Boolean ageConfirmed,
        @NotNull(message = "약관 동의 정보가 없어요") @Valid List<TermsAgreementRequest> agreedTerms) {

    /**
     * @param type 약관 종류
     * @param version 동의한 문서의 판
     */
    public record TermsAgreementRequest(
            @NotNull(message = "약관 종류가 없어요") TermsType type,
            @NotBlank(message = "약관 판이 없어요") @Size(max = 20, message = "약관 판이 올바르지 않아요") String version) {}
}
