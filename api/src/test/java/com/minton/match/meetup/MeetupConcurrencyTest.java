package com.minton.match.meetup;

import static com.minton.match.support.Api.bearer;
import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.support.Api;
import com.minton.match.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * 모집 글 올리기의 동시 요청 (T36).
 *
 * <p>급수 구간이 겹치는지는 한 요청 안에서 모두 확인하므로(글을 만들 때 구간이 한꺼번에 들어온다) 동시 요청으로 겹칠 길이 없다. 구간을 나중에 고치는
 * 기능(S11)이 생기면 그때 겹침의 동시 요청 테스트를 넣는다.
 *
 * <p>지금 동시 요청이 문제되는 곳은 두 가지다: 같은 글이 두 번 올라가는 것(D35)과 글 수 제한(D30). 둘 다 회원 행을 잠근 뒤에 세어야 지켜진다.
 */
@IntegrationTest
class MeetupConcurrencyTest {

    @Autowired
    private RestTestClient client;

    @Test
    @DisplayName("같은 글을 동시에 여러 번 올려도 하나만 들어간다")
    void duplicatedAtOnce() throws Exception {
        String token = Api.signUpActive(client, "kakao-5001", "동시주최").accessToken();
        int attempts = 8;

        List<Integer> statuses = inParallel(attempts, () -> post(token, request -> request.put("areaCode", "11440")));

        assertThat(statuses.stream().filter(status -> status == 201).count())
                .describedAs("하나만 올라간다")
                .isEqualTo(1);
        assertThat(statuses).allMatch(status -> status == 201 || status == 409 || status == 503);
        assertThat(countOpenMeetups(token, "11440")).isEqualTo(1);
    }

    @Test
    @DisplayName("글 수 제한이 찬 상태에서 동시에 올려도 한도를 넘지 않는다")
    void openLimitAtOnce() throws Exception {
        String token = Api.signUpActive(client, "kakao-5002", "한도주최").accessToken();
        // 한도(10)에서 하나 모자라게 채운다
        for (int index = 0; index < 9; index++) {
            String placeName = "마포체육관" + index;
            Meetups.create(client, token, request -> {
                request.put("areaCode", "11470");
                request.put("placeName", placeName);
            });
        }

        // 서로 다른 글 두 건을 동시에 올린다. 먼저 세고 나서 잠그면 둘 다 통과해 11개가 된다
        List<Integer> statuses = inParallel(
                2,
                index -> post(token, request -> {
                    request.put("areaCode", "11470");
                    request.put("placeName", "마포체육관추가" + index);
                }));

        assertThat(statuses.stream().filter(status -> status == 201).count())
                .describedAs("하나만 올라간다")
                .isEqualTo(1);
        assertThat(countOpenMeetups(token, "11470"))
                .describedAs("한도를 넘지 않는다")
                .isEqualTo(10);
    }

    private List<Integer> inParallel(int attempts, java.util.function.IntFunction<Integer> action) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int index = 0; index < attempts; index++) {
            int current = index;
            futures.add(pool.submit(() -> {
                start.await();
                return action.apply(current);
            }));
        }
        start.countDown();

        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statuses.add(future.get(60, TimeUnit.SECONDS));
        }
        pool.shutdownNow();
        return statuses;
    }

    private List<Integer> inParallel(int attempts, java.util.function.Supplier<Integer> action) throws Exception {
        return inParallel(attempts, index -> action.get());
    }

    private int post(String token, java.util.function.Consumer<Map<String, Object>> customizer) {
        return client.post()
                .uri("/api/v1/meetups")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Meetups.request(customizer))
                .exchange()
                .returnResult(String.class)
                .getStatus()
                .value();
    }

    private int countOpenMeetups(String token, String areaCode) {
        Map<?, ?> body = client.get()
                .uri("/api/v1/meetups?areaCodes=" + areaCode + "&size=50")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody();
        return ((List<?>) body.get("items")).size();
    }
}
