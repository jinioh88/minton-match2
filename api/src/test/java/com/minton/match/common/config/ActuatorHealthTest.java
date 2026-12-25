package com.minton.match.common.config;

import com.minton.match.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.client.RestTestClient;

@IntegrationTest
class ActuatorHealthTest {

    @Autowired
    private RestTestClient restTestClient;

    @Test
    @DisplayName("상태 확인 주소가 UP을 돌려주고 자세한 내용은 숨긴다")
    void health() {
        restTestClient
                .get()
                .uri("/actuator/health")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo("UP")
                // 어느 구성 요소가 왜 문제인지는 외부에 알리지 않는다
                .jsonPath("$.components")
                .doesNotExist()
                .jsonPath("$.details")
                .doesNotExist();
    }

    @Test
    @DisplayName("상태 확인 말고 다른 Actuator 주소는 열리지 않는다")
    void otherEndpointsAreClosed() {
        restTestClient.get().uri("/actuator/env").exchange().expectStatus().isNotFound();
    }

    @Test
    @DisplayName("코드에서 만든 OpenAPI 명세가 열린다")
    void apiDocs() {
        restTestClient
                .get()
                .uri("/v3/api-docs")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .value(body -> org.assertj.core.api.Assertions.assertThat(body).contains("minton-match API"));
    }
}
