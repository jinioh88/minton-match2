package com.minton.match.member.web;

import com.minton.match.auth.domain.SocialAccount;
import com.minton.match.auth.domain.SocialProvider;
import com.minton.match.auth.repository.SocialAccountRepository;
import com.minton.match.auth.service.AccessTokenService;
import com.minton.match.common.error.BusinessException;
import com.minton.match.common.error.CommonErrorCode;
import com.minton.match.common.web.CurrentMember;
import com.minton.match.member.domain.Member;
import com.minton.match.member.service.MemberService;
import com.minton.match.member.web.dto.MyProfileResponse;
import com.minton.match.member.web.dto.NicknameAvailabilityResponse;
import com.minton.match.member.web.dto.ProfileCreateRequest;
import com.minton.match.member.web.dto.ProfileUpdateRequest;
import com.minton.match.member.web.dto.SignupCompletedResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Clock;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 회원과 프로필 (S02). */
@Tag(name = "member", description = "회원과 프로필 (S02)")
@Validated
@RestController
@RequestMapping("/api/v1/members")
public class MemberController {

    private final MemberService memberService;
    private final SocialAccountRepository socialAccountRepository;
    private final AccessTokenService accessTokenService;
    private final Clock clock;

    public MemberController(
            MemberService memberService,
            SocialAccountRepository socialAccountRepository,
            AccessTokenService accessTokenService,
            Clock clock) {
        this.memberService = memberService;
        this.socialAccountRepository = socialAccountRepository;
        this.accessTokenService = accessTokenService;
        this.clock = clock;
    }

    @Operation(summary = "내 프로필 보기")
    @Transactional(readOnly = true)
    @GetMapping("/me")
    public MyProfileResponse me() {
        Long memberId = CurrentMember.id();
        return toResponse(memberService.get(memberId), memberId);
    }

    @Operation(
            summary = "프로필 입력 (가입 마무리)",
            description = "성공하면 새 접근 토큰을 함께 준다. 앱은 가지고 있던 접근 토큰을 바꿔야 한다.")
    @Transactional
    @PostMapping("/me/profile")
    public SignupCompletedResponse completeProfile(@Valid @RequestBody ProfileCreateRequest request) {
        Long memberId = CurrentMember.id();
        Member member = memberService.completeProfile(memberId, request.toCommand());
        return new SignupCompletedResponse(
                toResponse(member, memberId),
                accessTokenService.createAccessToken(member.id(), member.status(), clock.instant()),
                accessTokenService.accessTokenTtlSeconds());
    }

    @Operation(summary = "프로필 수정")
    @Transactional
    @PatchMapping("/me/profile")
    public MyProfileResponse updateProfile(@Valid @RequestBody ProfileUpdateRequest request) {
        if (request.isEmpty()) {
            throw new BusinessException(CommonErrorCode.INVALID_REQUEST, "바꿀 항목이 없음");
        }
        Long memberId = CurrentMember.id();
        return toResponse(memberService.updateProfile(memberId, request.toCommand()), memberId);
    }

    @Operation(summary = "닉네임을 쓸 수 있는지 확인")
    @GetMapping("/nickname-availability")
    public NicknameAvailabilityResponse nicknameAvailability(
            @RequestParam @NotBlank(message = "닉네임을 적어 주세요") String nickname) {
        return NicknameAvailabilityResponse.from(memberService.checkAvailability(nickname, CurrentMember.id()));
    }

    private MyProfileResponse toResponse(Member member, Long memberId) {
        List<SocialProvider> providers = socialAccountRepository.findAllByMemberId(memberId).stream()
                .map(SocialAccount::provider)
                .toList();
        return MyProfileResponse.of(member, providers, memberService.optionalInfoConsent(memberId));
    }
}
