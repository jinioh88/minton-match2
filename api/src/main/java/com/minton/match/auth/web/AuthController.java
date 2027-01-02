package com.minton.match.auth.web;

import com.minton.match.auth.domain.TermsType;
import com.minton.match.auth.service.AuthResult;
import com.minton.match.auth.service.AuthService;
import com.minton.match.auth.service.SignupCommand;
import com.minton.match.auth.web.dto.LoginResponse;
import com.minton.match.auth.web.dto.RefreshRequest;
import com.minton.match.auth.web.dto.SignupRequest;
import com.minton.match.auth.web.dto.SocialLoginRequest;
import com.minton.match.auth.web.dto.SocialLoginResponse;
import com.minton.match.auth.web.dto.TokensResponse;
import com.minton.match.common.support.ConcurrencyRetry;
import com.minton.match.common.web.CurrentMember;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 로그인과 가입 (S01). */
@Tag(name = "auth", description = "로그인과 가입 (S01)")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final ConcurrencyRetry concurrencyRetry;

    public AuthController(AuthService authService, ConcurrencyRetry concurrencyRetry) {
        this.authService = authService;
        this.concurrencyRetry = concurrencyRetry;
    }

    @Operation(summary = "소셜 로그인")
    @PostMapping("/social-login")
    public SocialLoginResponse socialLogin(@Valid @RequestBody SocialLoginRequest request) {
        AuthResult result = authService.socialLogin(request.provider(), request.providerAccessToken());
        return SocialLoginResponse.from(result);
    }

    @Operation(summary = "가입 (약관 동의)")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/signup")
    public LoginResponse signUp(@Valid @RequestBody SignupRequest request) {
        Map<TermsType, String> agreed = new LinkedHashMap<>();
        request.agreedTerms().forEach(terms -> agreed.put(terms.type(), terms.version()));
        AuthResult.LoggedIn result =
                authService.signUp(new SignupCommand(request.signupToken(), request.ageConfirmed(), agreed));
        return LoginResponse.from(result);
    }

    @Operation(
            summary = "토큰 재발급",
            description = "같은 토큰으로 요청이 몰려 잠금 경합이 나면 서버가 몇 번 다시 해 본다. 그래도 안 되면 503이다.")
    @PostMapping("/token")
    public TokensResponse refresh(@Valid @RequestBody RefreshRequest request) {
        // 여기서 다시 해야 트랜잭션이 새로 시작한다. AuthService.refresh 안에서 다시 하면 소용이 없다.
        return TokensResponse.from(
                concurrencyRetry.call("토큰 재발급", () -> authService.refresh(request.refreshToken())));
    }

    @Operation(summary = "로그아웃", description = "이 계정의 갱신 토큰을 모두 버린다. 다른 기기에서도 로그아웃된다.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PostMapping("/logout")
    public void logout() {
        Long memberId = CurrentMember.id();
        // 회원 행을 잠그므로 경합이 날 수 있다. 트랜잭션 밖에서 다시 한다
        concurrencyRetry.call("로그아웃", () -> {
            authService.logout(memberId);
            return null;
        });
    }
}
