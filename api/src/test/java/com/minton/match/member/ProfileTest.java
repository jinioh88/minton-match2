package com.minton.match.member;

import static com.minton.match.support.Api.bearer;
import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.support.Api;
import com.minton.match.support.IntegrationTest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/** 닉네임, 성별, 급수, 선호 동네 (S02). */
@IntegrationTest
class ProfileTest {

    @Autowired
    private RestTestClient client;

    @Test
    @DisplayName("필수 항목을 모두 입력하면 가입이 끝난다")
    void completeProfile() {
        String token = Api.signUp(client, "kakao-2001").accessToken();

        client.post()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "nickname", "셔틀콕",
                        "gender", "FEMALE",
                        "skillLevel", "C",
                        "areaCodes", List.of("11680", "11650", "41285"),
                        "careerMonths", 18,
                        "introduction", "  주말에 칩니다  "))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo("ACTIVE")
                .jsonPath("$.nickname")
                .isEqualTo("셔틀콕")
                .jsonPath("$.skillLevelSelfReported")
                .isEqualTo(true)
                .jsonPath("$.skillLevelUpdatedAt")
                .doesNotExist()
                .jsonPath("$.areas.length()")
                .isEqualTo(3)
                .jsonPath("$.areas[0].name")
                .isEqualTo("서초구")
                .jsonPath("$.careerMonths")
                .isEqualTo(18)
                .jsonPath("$.introduction")
                .isEqualTo("주말에 칩니다")
                .jsonPath("$.lessonMonths")
                .doesNotExist()
                .jsonPath("$.linkedProviders[0]")
                .isEqualTo("KAKAO");
    }

    @Test
    @DisplayName("선호 동네가 네 곳이면 입력할 수 없다")
    void atMostThreeAreas() {
        String token = Api.signUp(client, "kakao-2002").accessToken();

        client.post()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(profile("동네넷", List.of("11680", "11650", "41285", "11710")))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("INVALID_REQUEST")
                .jsonPath("$.fields[0].field")
                .isEqualTo("areaCodes");
    }

    @Test
    @DisplayName("고를 수 없는 동네는 입력할 수 없다")
    void onlySeoulAndGoyang() {
        String token = Api.signUp(client, "kakao-2003").accessToken();

        client.post()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(profile("부산사람", List.of("26110")))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("AREA_NOT_FOUND");
    }

    @Test
    @DisplayName("닉네임은 겹칠 수 없다")
    void nicknameIsUnique() {
        Api.signUpActive(client, "kakao-2004", "먼저온사람");
        String token = Api.signUp(client, "kakao-2005").accessToken();

        client.post()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(profile("먼저온사람", List.of("11680")))
                .exchange()
                .expectStatus()
                .isEqualTo(org.springframework.http.HttpStatus.CONFLICT)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("NICKNAME_DUPLICATED");
    }

    @Test
    @DisplayName("닉네임에 특수문자를 쓸 수 없다")
    void nicknameFormat() {
        String token = Api.signUp(client, "kakao-2006").accessToken();

        client.post()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(profile("셔틀@콕", List.of("11680")))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("INVALID_REQUEST");
    }

    @Test
    @DisplayName("프로필은 두 번 입력할 수 없다")
    void profileOnlyOnce() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2007", "한번만");

        client.post()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(profile("다시입력", List.of("11680")))
                .exchange()
                .expectStatus()
                .isEqualTo(org.springframework.http.HttpStatus.CONFLICT)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("PROFILE_ALREADY_COMPLETED");
    }

    @Test
    @DisplayName("급수를 바꾸면 바꾼 날짜가 남는다")
    void skillLevelChangeIsRecorded() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2008", "급수바꿈");

        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("skillLevel", "B"))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.skillLevel")
                .isEqualTo("B")
                .jsonPath("$.skillLevelUpdatedAt")
                .isEqualTo("2026-12-23T00:00:00Z");
    }

    @Test
    @DisplayName("보낸 항목만 바뀌고, null을 보내면 선택 항목이 지워진다")
    void patchOnlyWhatIsSent() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2009", "일부만");
        String token = signedUp.accessToken();

        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("introduction", "잘 부탁합니다", "careerMonths", 24))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.nickname")
                .isEqualTo("일부만")
                .jsonPath("$.introduction")
                .isEqualTo("잘 부탁합니다");

        Map<String, Object> erase = new HashMap<>();
        erase.put("introduction", null);

        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(erase)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.introduction")
                .doesNotExist()
                .jsonPath("$.careerMonths")
                .isEqualTo(24);
    }

    @Test
    @DisplayName("바꿀 항목이 없으면 수정할 수 없다")
    void patchNeedsSomething() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2010", "빈수정");

        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .exchange()
                .expectStatus()
                .isBadRequest();
    }

    @Test
    @DisplayName("닉네임을 쓸 수 있는지 미리 확인한다")
    void nicknameAvailability() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2011", "이미쓰는중");
        String token = signedUp.accessToken();

        client.get()
                .uri("/api/v1/members/nickname-availability?nickname=아직없는이름")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.available")
                .isEqualTo(true)
                .jsonPath("$.reason")
                .doesNotExist();

        client.get()
                .uri("/api/v1/members/nickname-availability?nickname=이미쓰는중")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.available")
                .isEqualTo(false)
                .jsonPath("$.reason")
                .isEqualTo("DUPLICATED");

        client.get()
                .uri("/api/v1/members/nickname-availability?nickname=a")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.available")
                .isEqualTo(false)
                .jsonPath("$.reason")
                .isEqualTo("INVALID_FORMAT");
    }

    @Test
    @DisplayName("가입 시기를 볼 수 있다")
    void joinedAtIsVisible() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2012", "가입시기");

        client.get()
                .uri("/api/v1/members/me")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.joinedAt")
                .isEqualTo("2026-12-23T00:00:00Z");
    }

    private Map<String, Object> profile(String nickname, List<String> areaCodes) {
        return Map.of("nickname", nickname, "gender", "MALE", "skillLevel", "D", "areaCodes", areaCodes);
    }

    @Test
    @DisplayName("닉네임 두 글자는 쓸 수 있다")
    void shortNicknameIsAllowed() {
        String token = Api.signUp(client, "kakao-2013").accessToken();

        client.post()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(profile("가나", List.of("11680")))
                .exchange()
                .expectStatus()
                .isOk();

        assertThat(true).isTrue();
    }
}
