package com.minton.match.auth.service;

import com.minton.match.auth.domain.SocialAccount;
import com.minton.match.auth.domain.SocialProvider;
import com.minton.match.auth.domain.TermsAgreement;
import com.minton.match.auth.domain.TermsType;
import com.minton.match.auth.error.AuthErrorCode;
import com.minton.match.auth.repository.SocialAccountRepository;
import com.minton.match.auth.repository.TermsAgreementRepository;
import com.minton.match.auth.service.social.SocialUser;
import com.minton.match.auth.service.social.SocialVerifiers;
import com.minton.match.common.error.BusinessException;
import com.minton.match.common.error.CommonErrorCode;
import com.minton.match.member.domain.Member;
import com.minton.match.member.repository.MemberRepository;
import com.minton.match.notification.service.DeviceService;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 로그인, 가입, 토큰 재발급, 로그아웃 (S01). */
@Service
public class AuthService {

    private final SocialVerifiers socialVerifiers;
    private final SocialAccountRepository socialAccountRepository;
    private final MemberRepository memberRepository;
    private final TermsAgreementRepository termsAgreementRepository;
    private final AccessTokenService accessTokenService;
    private final RefreshTokenService refreshTokenService;
    private final DeviceService deviceService;
    private final Clock clock;

    public AuthService(
            SocialVerifiers socialVerifiers,
            SocialAccountRepository socialAccountRepository,
            MemberRepository memberRepository,
            TermsAgreementRepository termsAgreementRepository,
            AccessTokenService accessTokenService,
            RefreshTokenService refreshTokenService,
            DeviceService deviceService,
            Clock clock) {
        this.socialVerifiers = socialVerifiers;
        this.socialAccountRepository = socialAccountRepository;
        this.memberRepository = memberRepository;
        this.termsAgreementRepository = termsAgreementRepository;
        this.accessTokenService = accessTokenService;
        this.refreshTokenService = refreshTokenService;
        this.deviceService = deviceService;
        this.clock = clock;
    }

    /**
     * 소셜 로그인.
     *
     * <p>같은 제공사 회원 번호로 다시 로그인하면 늘 같은 계정이다. 처음 보는 계정이면 가입 토큰을 돌려준다.
     */
    @Transactional
    public AuthResult socialLogin(SocialProvider provider, String providerAccessToken) {
        SocialUser socialUser = socialVerifiers.verify(provider, providerAccessToken);
        Instant now = clock.instant();

        return socialAccountRepository
                .findByProviderAndProviderUserId(socialUser.provider(), socialUser.providerUserId())
                .map(account -> (AuthResult) new AuthResult.LoggedIn(account.member(), issueTokens(account.member(), now)))
                .orElseGet(() -> new AuthResult.SignupRequired(
                        accessTokenService.createSignupToken(socialUser.provider(), socialUser.providerUserId(), now),
                        accessTokenService.signupTokenTtlSeconds()));
    }

    /**
     * 약관 동의를 받아 회원을 만든다(A04).
     *
     * <p>이 단계를 마친 회원은 {@code PROFILE_REQUIRED} 상태이고, 프로필(S02)을 끝내야 다른 기능을 쓸 수 있다.
     */
    @Transactional
    public AuthResult.LoggedIn signUp(SignupCommand command) {
        if (!command.ageConfirmed()) {
            throw new BusinessException(AuthErrorCode.AGE_NOT_CONFIRMED);
        }
        Map<TermsType, String> agreed = command.agreedTerms();
        // 선택 정보 동의는 이용약관 동의와 묶지 않는다(L3, L10). 가입 단계에서는 프로필이 없어 받을 자리도 없다.
        if (!TermsType.SIGNUP_ALLOWED.containsAll(agreed.keySet())) {
            throw new BusinessException(CommonErrorCode.INVALID_REQUEST, "가입에서 받을 수 없는 약관 종류");
        }
        if (!agreed.keySet().containsAll(TermsType.REQUIRED)) {
            throw new BusinessException(AuthErrorCode.TERMS_NOT_AGREED);
        }

        AccessTokenService.SignupTokenPayload payload = accessTokenService.readSignupToken(command.signupToken());
        if (socialAccountRepository
                .findByProviderAndProviderUserId(payload.provider(), payload.providerUserId())
                .isPresent()) {
            throw new BusinessException(AuthErrorCode.ALREADY_SIGNED_UP);
        }

        Instant now = clock.instant();
        Member member = memberRepository.save(Member.signUp(now));
        agreed.forEach((type, version) ->
                termsAgreementRepository.save(TermsAgreement.agree(member, type, version, now)));
        try {
            socialAccountRepository.saveAndFlush(
                    SocialAccount.link(member, payload.provider(), payload.providerUserId(), now));
        } catch (DataIntegrityViolationException e) {
            // 같은 소셜 계정으로 동시에 가입을 눌렀을 때
            throw new BusinessException(AuthErrorCode.ALREADY_SIGNED_UP, e.getMessage());
        }

        return new AuthResult.LoggedIn(member, issueTokens(member, now));
    }

    /** 갱신 토큰을 새것으로 바꾼다. 쓴 토큰은 버린다. */
    @Transactional
    public Tokens refresh(String refreshToken) {
        Instant now = clock.instant();
        Long memberId = refreshTokenService.consume(refreshToken, now);
        Member member = memberRepository
                .findById(memberId)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID, "없는 회원"));
        return issueTokens(member, now);
    }

    /**
     * 로그아웃한다. <b>모든 기기에서 로그아웃된다.</b>
     *
     * <p>푸시 기기 등록도 모두 지운다 (app R11 ③, D38). 로그아웃하고도 알림이 오면 안 되기 때문이다.
     *
     * <p>로그아웃 시각을 회원에 남기는 이유는 <b>접근 토큰이 최대 30분 더 살아 있어서다.</b> 그사이 그 토큰으로
     * 기기를 다시 등록하면 알림이 계속 온다. 등록할 때 토큰의 발급 시각을 이 값과 견줘 막는다 (app R13 ①).
     */
    @Transactional
    public void logout(Long memberId) {
        // 잠금이 이 트랜잭션의 첫 조회여야 한다 (ADR 0004). 기기 등록도 같은 행을 잠그므로,
        // 등록이 마지막 로그아웃 시각을 읽은 뒤 로그아웃이 끝나 기기가 남는 일이 없다
        Member member = memberRepository
                .findByIdForUpdate(memberId)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.UNAUTHORIZED, "없는 회원"));
        member.logOut(clock.instant());
        refreshTokenService.revokeAll(memberId);
        deviceService.forgetAllOf(memberId);
    }

    private Tokens issueTokens(Member member, Instant now) {
        return new Tokens(
                accessTokenService.createAccessToken(member.id(), member.status(), now),
                accessTokenService.accessTokenTtlSeconds(),
                refreshTokenService.issue(member.id(), now),
                refreshTokenService.refreshTokenTtlSeconds());
    }
}
