package com.minton.match.common.reference;

import com.minton.match.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.client.RestTestClient;

/** 급수와 동네 목록. 비회원도 볼 수 있다. */
@IntegrationTest
class ReferenceTest {

    @Autowired
    private RestTestClient client;

    @Test
    @DisplayName("급수 여섯 개가 낮은 급수부터 나오고 설명이 들어 있다")
    void skillLevels() {
        client.get()
                .uri("/api/v1/skill-levels")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.length()")
                .isEqualTo(6)
                .jsonPath("$[0].level")
                .isEqualTo("BEGINNER")
                .jsonPath("$[0].label")
                .isEqualTo("초심")
                .jsonPath("$[0].order")
                .isEqualTo(1)
                .jsonPath("$[0].description")
                .isEqualTo("시작한 지 2년이 안 됐고, 대회에 나간 적이 없어요")
                .jsonPath("$[4].level")
                .isEqualTo("A")
                .jsonPath("$[5].level")
                .isEqualTo("S")
                .jsonPath("$[5].order")
                .isEqualTo(6)
                .jsonPath("$[5].description")
                .isEqualTo("선수로 활동한 적이 있어요");
    }

    @Test
    @DisplayName("서울 25개 구와 고양시 3개 구만 고를 수 있다")
    void areas() {
        client.get()
                .uri("/api/v1/areas")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.length()")
                .isEqualTo(2)
                .jsonPath("$[0].sido")
                .isEqualTo("서울특별시")
                .jsonPath("$[0].areas.length()")
                .isEqualTo(25)
                .jsonPath("$[1].sido")
                .isEqualTo("경기도 고양시")
                .jsonPath("$[1].areas.length()")
                .isEqualTo(3)
                .jsonPath("$[1].areas[0].name")
                .isEqualTo("덕양구");
    }
}
