package com.minton.match.common.config;

import com.minton.match.auth.error.AuthErrorCode;
import com.minton.match.common.web.SecurityErrorWriter;
import org.springframework.boot.actuate.autoconfigure.endpoint.web.WebEndpointProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 비회원이 볼 수 있는 주소와 토큰이 필요한 주소를 나눈다.
 *
 * <p>프로필을 입력하지 않은 회원({@code ROLE_SIGNUP})은 조회와 프로필 입력, 로그아웃만 할 수 있다(T15).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /**
     * 가입을 마치지 않아도 쓸 수 있는 주소.
     *
     * <p>프로필 입력(`POST /me/profile`)은 메서드를 따로 지정해 허용한다. 여기에 경로만 넣으면 프로필 수정(`PATCH`)까지 열린다.
     */
    private static final String[] SIGNUP_ALLOWED = {
        "/api/v1/members/me", "/api/v1/members/nickname-availability", "/api/v1/auth/logout"
    };

    /** 비회원도 볼 수 있는 주소. */
    private static final String[] PUBLIC = {
        "/api/v1/auth/social-login",
        "/api/v1/auth/signup",
        "/api/v1/auth/token",
        "/api/v1/skill-levels",
        "/api/v1/areas",
        // 로그인이 저절로 풀린 기기도 자기 등록을 지울 수 있어야 한다 (app R11 ④).
        // 설치 ID를 아는 것은 그 기기뿐이고, 할 수 있는 일은 알림을 끊는 것뿐이다
        "/api/v1/devices/unregister",
        "/v3/api-docs/**",
        "/swagger-ui/**",
        "/swagger-ui.html"
    };

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            MemberJwtAuthenticationConverter jwtAuthenticationConverter,
            SecurityErrorWriter errorWriter,
            WebEndpointProperties webEndpointProperties)
            throws Exception {
        String actuator = webEndpointProperties.getBasePath() + "/**";

        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(actuator)
                        .permitAll()
                        .requestMatchers(PUBLIC)
                        .permitAll()
                        // 모집 글 조회는 비회원도 된다. 경로만 넣으면 글 올리기(POST)까지 열리므로 메서드까지 지정한다.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/meetups",
                                "/api/v1/meetups/calendar",
                                "/api/v1/meetups/{meetupId}")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/members/me/profile")
                        .hasAnyRole("SIGNUP", "MEMBER")
                        .requestMatchers(SIGNUP_ALLOWED)
                        .hasAnyRole("SIGNUP", "MEMBER")
                        // 프로필 수정은 가입을 마친 회원만 한다
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/members/me/profile")
                        .hasRole("MEMBER")
                        .anyRequest()
                        .hasRole("MEMBER"))
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(
                                jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
                        // 토큰이 올바르지 않을 때도 우리 오류 형식으로 답한다. 기본 동작은 본문 없이 401만 내보낸다.
                        .authenticationEntryPoint((request, response, exception) ->
                                errorWriter.write(response, AuthErrorCode.UNAUTHORIZED)))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, exception) ->
                                errorWriter.write(response, AuthErrorCode.UNAUTHORIZED))
                        .accessDeniedHandler((request, response, exception) ->
                                errorWriter.write(response, AuthErrorCode.PROFILE_REQUIRED)));
        return http.build();
    }
}
