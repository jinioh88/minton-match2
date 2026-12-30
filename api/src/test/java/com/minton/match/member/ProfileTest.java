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
                        "introduction", "  주말에 칩니다  ",
                        "optionalInfoConsent", Map.of("version", "2026-12-01")))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.profile.status")
                .isEqualTo("ACTIVE")
                .jsonPath("$.profile.nickname")
                .isEqualTo("셔틀콕")
                .jsonPath("$.profile.skillLevelSelfReported")
                .isEqualTo(true)
                .jsonPath("$.profile.skillLevelUpdatedAt")
                .doesNotExist()
                .jsonPath("$.profile.areas.length()")
                .isEqualTo(3)
                .jsonPath("$.profile.areas[0].name")
                .isEqualTo("서초구")
                .jsonPath("$.profile.careerMonths")
                .isEqualTo(18)
                .jsonPath("$.profile.introduction")
                .isEqualTo("주말에 칩니다")
                .jsonPath("$.profile.lessonMonths")
                .doesNotExist()
                .jsonPath("$.profile.linkedProviders[0]")
                .isEqualTo("KAKAO")
                .jsonPath("$.accessToken")
                .exists()
                .jsonPath("$.accessTokenExpiresIn")
                .isEqualTo(1800);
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
    @DisplayName("대소문자만 다른 닉네임은 같은 닉네임으로 본다")
    void nicknameIsCaseInsensitive() {
        Api.signUpActive(client, "kakao-2017", "Shuttle");
        String token = Api.signUp(client, "kakao-2018").accessToken();

        // MySQL의 기본 콜레이션(utf8mb4_0900_ai_ci)이 대소문자를 구분하지 않아서다.
        // 닉네임에서는 사칭을 막아 주므로 그대로 둔다.
        client.post()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(profile("shuttle", List.of("11680")))
                .exchange()
                .expectStatus()
                .isEqualTo(org.springframework.http.HttpStatus.CONFLICT)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("NICKNAME_DUPLICATED");
    }

    @Test
    @DisplayName("선호 동네를 하나 남기고 더할 수 있다")
    void keepOneAreaAndAddAnother() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2022", "동네추가");
        // signUpActive가 11680 한 곳으로 만든다. 그대로 두고 한 곳을 더한다.
        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("areaCodes", List.of("11680", "11410")))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.areas.length()")
                .isEqualTo(2)
                .jsonPath("$.areas[0].code")
                .isEqualTo("11410")
                .jsonPath("$.areas[1].code")
                .isEqualTo("11680");
    }

    @Test
    @DisplayName("같은 동네를 그대로 보내도 저장된다")
    void sameAreasAreIdempotent() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2023", "동네그대로");

        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("areaCodes", List.of("11680")))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.areas.length()")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("동네를 일부만 바꾼다")
    void replacePartOfAreas() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2024", "동네교체");
        String token = signedUp.accessToken();

        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("areaCodes", List.of("11680", "11410", "41285")))
                .exchange()
                .expectStatus()
                .isOk();

        // 11680은 남기고 11410을 빼고 11710을 더한다
        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("areaCodes", List.of("11680", "41285", "11710")))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.areas.length()")
                .isEqualTo(3)
                .jsonPath("$.areas[0].code")
                .isEqualTo("11680")
                .jsonPath("$.areas[1].code")
                .isEqualTo("11710")
                .jsonPath("$.areas[2].code")
                .isEqualTo("41285");
    }

    @Test
    @DisplayName("닉네임 없이 확인을 부르면 400이다")
    void nicknameAvailabilityNeedsParameter() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2025", "파라미터없음");

        client.get()
                .uri("/api/v1/members/nickname-availability")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("INVALID_REQUEST")
                .jsonPath("$.fields[0].field")
                .isEqualTo("nickname");
    }

    @Test
    @DisplayName("내 닉네임의 대소문자만 바꿀 수 있다")
    void canChangeOwnNicknameCase() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2019", "CaseChange");

        // 대소문자를 구분하지 않는 콜레이션 때문에 자기 자신과 겹치면 안 된다.
        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("nickname", "casechange"))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.nickname")
                .isEqualTo("casechange");
    }

    @Test
    @DisplayName("내가 쓰는 닉네임은 쓸 수 있다고 알려준다")
    void ownNicknameIsAvailable() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2020", "내닉네임");

        client.get()
                .uri("/api/v1/members/nickname-availability?nickname=내닉네임")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.available")
                .isEqualTo(true);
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
                .body(Map.of(
                        "introduction",
                        "잘 부탁합니다",
                        "careerMonths",
                        24,
                        "optionalInfoConsent",
                        Map.of("version", "2026-12-01")))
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
        Api.signUpActive(client, "kakao-2011", "이미쓰는중");
        // 남이 쓰는 닉네임인지 보는 것이므로 다른 회원으로 확인한다.
        String token = Api.signUpActive(client, "kakao-2021", "확인하는사람").accessToken();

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

    @Test
    @DisplayName("프로필을 마치면 ACTIVE 권한이 담긴 새 접근 토큰을 함께 준다")
    void profileCompletionReturnsNewAccessToken() {
        String oldToken = Api.signUp(client, "kakao-2014").accessToken();

        String newToken = client.post()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, oldToken))
                .contentType(MediaType.APPLICATION_JSON)
                .body(profile("새토큰", List.of("11680")))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody()
                .get("accessToken")
                .toString();

        assertThat(newToken).isNotEqualTo(oldToken);

        // 새 토큰은 ACTIVE 권한이라, 가입을 마친 회원만 쓸 수 있는 프로필 수정이 403이 아니라 200이다
        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, newToken))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("skillLevel", "C"))
                .exchange()
                .expectStatus()
                .isOk();
    }

    @Test
    @DisplayName("동의 없이 선택 정보를 적을 수 없다")
    void optionalInfoNeedsConsent() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2026", "동의없음");

        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("introduction", "동의 없이 적어 본다"))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("OPTIONAL_INFO_CONSENT_REQUIRED");
    }

    @Test
    @DisplayName("선택 정보를 지울 때는 동의가 필요 없다")
    void clearingOptionalInfoNeedsNoConsent() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2027", "지우기만");
        Map<String, Object> erase = new HashMap<>();
        erase.put("introduction", null);
        erase.put("careerMonths", null);

        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(erase)
                .exchange()
                .expectStatus()
                .isOk();
    }

    @Test
    @DisplayName("한 번 동의하면 다시 보내지 않아도 된다")
    void consentIsRememberedForLaterEdits() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2028", "한번동의");
        String token = signedUp.accessToken();

        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("introduction", "처음 적는다", "optionalInfoConsent", Map.of("version", "2026-12-01")))
                .exchange()
                .expectStatus()
                .isOk();

        // 두 번째부터는 동의 없이 고칠 수 있다
        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("introduction", "다시 고친다", "careerMonths", 30))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.introduction")
                .isEqualTo("다시 고친다")
                .jsonPath("$.careerMonths")
                .isEqualTo(30);
    }

    @Test
    @DisplayName("내 프로필에서 선택 정보 동의 여부를 본다")
    void profileShowsConsentState() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2029", "동의상태");
        String token = signedUp.accessToken();

        client.get()
                .uri("/api/v1/members/me")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                // 동의한 적이 없으면 null이 온다. 다른 선택 항목(careerMonths 등)과 같은 방식이다.
                .jsonPath("$.optionalInfoConsent")
                .isEmpty();

        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("careerMonths", 12, "optionalInfoConsent", Map.of("version", "2026-12-01")))
                .exchange()
                .expectStatus()
                .isOk();

        client.get()
                .uri("/api/v1/members/me")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.optionalInfoConsent.version")
                .isEqualTo("2026-12-01")
                .jsonPath("$.optionalInfoConsent.agreedAt")
                .isEqualTo("2026-12-23T00:00:00Z");
    }

    @Test
    @DisplayName("가입할 때 선택 정보를 동의와 함께 적을 수 있다")
    void optionalInfoAtSignup() {
        String token = Api.signUp(client, "kakao-2030").accessToken();

        client.post()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "nickname", "가입때적음",
                        "gender", "MALE",
                        "skillLevel", "D",
                        "areaCodes", List.of("11680"),
                        "lessonMonths", 6,
                        "optionalInfoConsent", Map.of("version", "2026-12-01")))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.profile.lessonMonths")
                .isEqualTo(6)
                .jsonPath("$.profile.optionalInfoConsent.version")
                .isEqualTo("2026-12-01");
    }

    @Test
    @DisplayName("가입할 때 선택 정보를 동의 없이 적을 수 없다")
    void optionalInfoAtSignupNeedsConsent() {
        String token = Api.signUp(client, "kakao-2031").accessToken();

        client.post()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "nickname", "동의없이가입",
                        "gender", "MALE",
                        "skillLevel", "D",
                        "areaCodes", List.of("11680"),
                        "lessonMonths", 6))
                .exchange()
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("OPTIONAL_INFO_CONSENT_REQUIRED");
    }

    private Map<String, Object> profile(String nickname, List<String> areaCodes) {
        return Map.of("nickname", nickname, "gender", "MALE", "skillLevel", "D", "areaCodes", areaCodes);
    }

    @Test
    @DisplayName("선수 출신은 급수 S로 가입한다")
    void skillLevelS() {
        String token = Api.signUp(client, "kakao-2015").accessToken();

        client.post()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "nickname", "선수출신",
                        "gender", "FEMALE",
                        "skillLevel", "S",
                        "areaCodes", List.of("11680")))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.profile.skillLevel")
                .isEqualTo("S");
    }

    @Test
    @DisplayName("급수를 S로 바꿀 수 있다")
    void changeSkillLevelToS() {
        Api.Json signedUp = Api.signUpActive(client, "kakao-2016", "에스로변경");

        client.patch()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("skillLevel", "S"))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.skillLevel")
                .isEqualTo("S");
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
