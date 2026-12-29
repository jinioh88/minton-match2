package com.minton.match.auth.service.social;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.minton.match.auth.domain.SocialProvider;
import com.minton.match.common.error.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** 카카오 응답을 읽는 부분만 따로 본다. 실제 카카오 서버는 부르지 않는다. */
class KakaoVerifierTest {

    private static final long OUR_APP_ID = 123456L;
    private static final String TOKEN_INFO_URL = "https://kapi.kakao.com/v1/user/access_token_info";

    private MockRestServiceServer server;
    private KakaoVerifier verifier;

    private void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        verifier = new KakaoVerifier(builder, new KakaoProperties(OUR_APP_ID, null));
    }

    @Test
    @DisplayName("우리 앱에 발급된 토큰이면 카카오 회원 번호를 돌려준다")
    void verifiesOurToken() {
        setUp();
        server.expect(requestTo(TOKEN_INFO_URL))
                .andExpect(header("Authorization", "Bearer kakao-access-token"))
                .andRespond(withSuccess(
                        "{\"id\":4047123456,\"expires_in\":7199,\"app_id\":123456}", MediaType.APPLICATION_JSON));

        SocialUser user = verifier.verify("kakao-access-token");

        assertThat(user.provider()).isEqualTo(SocialProvider.KAKAO);
        assertThat(user.providerUserId()).isEqualTo("4047123456");
        server.verify();
    }

    @Test
    @DisplayName("다른 앱에 발급된 토큰은 막는다")
    void rejectsOtherAppToken() {
        setUp();
        server.expect(requestTo(TOKEN_INFO_URL))
                .andRespond(withSuccess("{\"id\":4047123456,\"app_id\":999999}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> verifier.verify("남의-앱-토큰"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("INVALID_SOCIAL_TOKEN");
    }

    @Test
    @DisplayName("카카오가 토큰을 거절하면 막는다")
    void rejectsExpiredToken() {
        setUp();
        server.expect(requestTo(TOKEN_INFO_URL))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"msg\":\"this access token does not exist\",\"code\":-401}"));

        assertThatThrownBy(() -> verifier.verify("만료된-토큰"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("INVALID_SOCIAL_TOKEN");
    }

    @Test
    @DisplayName("헤더에 담을 수 없는 토큰은 카카오를 부르지 않고 막는다")
    void rejectsMalformedToken() {
        setUp();
        // 서버에 아무 요청도 기대하지 않는다. 호출하면 server.verify()에서 걸린다.

        assertThatThrownBy(() -> verifier.verify("가짜-토큰"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("INVALID_SOCIAL_TOKEN");

        server.verify();
    }

    @Test
    @DisplayName("앱 번호를 설정하지 않으면 카카오 로그인이 동작하지 않는다")
    void appIdIsRequired() {
        RestClient.Builder builder = RestClient.builder();
        KakaoVerifier unconfigured = new KakaoVerifier(builder, new KakaoProperties(null, null));

        assertThatThrownBy(() -> unconfigured.verify("아무거나"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("카카오 앱 번호가 설정되지 않음");
    }
}
