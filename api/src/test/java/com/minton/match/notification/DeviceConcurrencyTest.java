package com.minton.match.notification;

import static com.minton.match.support.Api.bearer;
import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.notification.repository.DeviceRepository;
import com.minton.match.support.Api;
import com.minton.match.support.FixedClockConfiguration;
import com.minton.match.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * 기기 등록과 로그아웃의 동시 요청 (S13, T72).
 *
 * <p>2027-01-02에 공통 세션이 찾은 여섯 가지 조합이다. 차례대로 보내면 다 맞았지만 <b>겹치면 {@code 500}이
 * 나고 로그아웃이 통째로 되돌려졌다.</b> 고친 뒤로는 {@code 500}이 나오지 않고, 로그아웃이 이기면 기기가 남지
 * 않는다.
 *
 * <p>막는 방법은 둘이다 — <b>등록과 로그아웃이 모두 회원 행을 먼저 잠그고</b>(ADR 0004), 지우는 것은
 * <b>조건으로 한 번에</b> 한다(읽고 나서 하나씩 지우지 않는다).
 */
@IntegrationTest
class DeviceConcurrencyTest {

    private static final int ATTEMPTS = 3;

    @Autowired
    private RestTestClient client;

    @Autowired
    private FixedClockConfiguration.MutableClock clock;

    @Autowired
    private DeviceRepository deviceRepository;

    @AfterEach
    void resetClock() {
        clock.set(FixedClockConfiguration.FIXED_NOW);
    }

    @Test
    @DisplayName("로그아웃과 기기 지우기가 겹쳐도 로그아웃이 되돌려지지 않는다")
    void logoutAndUnregister() throws Exception {
        Api.Json member = Api.signUpActive(client, "kakao-9901", "로그아웃겹침");
        register(member.accessToken(), "fid-9901");
        clock.set(FixedClockConfiguration.FIXED_NOW.plusSeconds(1));

        List<Integer> statuses = inParallel(List.of(
                () -> logoutStatus(member.accessToken()), () -> unregisterStatus("fid-9901")));

        assertThat(statuses).describedAs("어느 쪽도 500이면 안 된다").doesNotContain(500);
        assertThat(statuses.get(0)).describedAs("로그아웃은 끝까지 간다").isEqualTo(204);
        // 통째로 되돌려졌다면 갱신 토큰이 계속 쓰인다
        assertThat(refreshStatus(member.refreshToken()))
                .describedAs("로그아웃이 되돌려지면 갱신 토큰이 살아 있다")
                .isEqualTo(401);
        assertThat(deviceRepository.findByInstallationId("fid-9901")).isEmpty();
    }

    @Test
    @DisplayName("로그아웃을 동시에 두 번 해도 500이 나지 않는다")
    void doubleLogout() throws Exception {
        Api.Json member = Api.signUpActive(client, "kakao-9902", "두번로그아웃");
        register(member.accessToken(), "fid-9902");
        clock.set(FixedClockConfiguration.FIXED_NOW.plusSeconds(1));

        List<Integer> statuses =
                inParallel(repeat(ATTEMPTS, () -> logoutStatus(member.accessToken())));

        assertThat(statuses).doesNotContain(500);
        assertThat(statuses).allMatch(status -> status == 204);
        assertThat(refreshStatus(member.refreshToken())).isEqualTo(401);
    }

    @Test
    @DisplayName("같은 기기를 동시에 여러 번 지워도 500이 나지 않는다")
    void concurrentUnregister() throws Exception {
        String token = Api.signUpActive(client, "kakao-9903", "동시지우기").accessToken();
        register(token, "fid-9903");

        List<Integer> statuses = inParallel(repeat(ATTEMPTS, () -> unregisterStatus("fid-9903")));

        assertThat(statuses)
                .describedAs("조건으로 한 번에 지우므로 0건이어도 성공이다")
                .allMatch(status -> status == 204);
        assertThat(deviceRepository.findByInstallationId("fid-9903")).isEmpty();
    }

    @Test
    @DisplayName("같은 기기를 동시에 여러 번 등록해도 500이 나지 않는다")
    void concurrentRegister() throws Exception {
        String token = Api.signUpActive(client, "kakao-9904", "동시등록").accessToken();

        List<Integer> statuses = inParallel(repeat(ATTEMPTS, () -> registerStatus(token, "fid-9904")));

        assertThat(statuses).doesNotContain(500);
        assertThat(statuses.stream().filter(status -> status == 201).count())
                .describedAs("처음 등록은 하나뿐이고 나머지는 갱신이다")
                .isEqualTo(1);
        assertThat(statuses.stream().filter(status -> status == 200).count()).isEqualTo(ATTEMPTS - 1);
    }

    @Test
    @DisplayName("두 회원이 같은 기기를 동시에 등록해도 500이 나지 않는다")
    void twoMembersSameDevice() throws Exception {
        String first = Api.signUpActive(client, "kakao-9905", "같은기기앞").accessToken();
        String second = Api.signUpActive(client, "kakao-9906", "같은기기뒤").accessToken();

        List<Integer> statuses = inParallel(
                List.of(() -> registerStatus(first, "fid-9905"), () -> registerStatus(second, "fid-9905")));

        // 회원 행이 서로 달라 잠금으로는 막히지 않는다. 유니크 제약에 걸린 쪽이 다시 해서 갱신으로 끝난다
        assertThat(statuses).doesNotContain(500);
        assertThat(statuses).contains(201);
        assertThat(deviceRepository.findByInstallationId("fid-9905"))
                .describedAs("기기 하나는 한 회원에게만 달린다")
                .isPresent();
    }

    @Test
    @DisplayName("한도에 찬 회원이 새 기기를 동시에 등록해도 500이 나지 않는다")
    void concurrentRegisterAtLimit() throws Exception {
        Api.Json member = Api.signUpActive(client, "kakao-9907", "한도동시");
        for (int index = 0; index < 10; index++) {
            clock.set(FixedClockConfiguration.FIXED_NOW.plusSeconds(index));
            register(member.accessToken(), "fid-9907-" + index);
        }
        clock.set(FixedClockConfiguration.FIXED_NOW.plusSeconds(100));

        List<Callable<Integer>> actions = new ArrayList<>();
        for (int index = 0; index < ATTEMPTS; index++) {
            String installationId = "fid-9907-new-" + index;
            actions.add(() -> registerStatus(member.accessToken(), installationId));
        }
        List<Integer> statuses = inParallel(actions);

        assertThat(statuses)
                .describedAs("오래된 것을 지우다 서로 부딪히면 안 된다")
                .doesNotContain(500);
        assertThat(deviceRepository.findAllByMemberIdOrderByUpdatedAtAsc(member.memberId()))
                .describedAs("한도를 넘지 않는다")
                .hasSizeLessThanOrEqualTo(10);
    }

    @Test
    @DisplayName("로그아웃과 새 기기 등록이 겹치면 기기가 남지 않는다")
    void logoutAndRegister() throws Exception {
        Api.Json member = Api.signUpActive(client, "kakao-9908", "로그아웃과등록");
        clock.set(FixedClockConfiguration.FIXED_NOW.plusSeconds(1));

        List<Integer> statuses = inParallel(List.of(
                () -> logoutStatus(member.accessToken()),
                () -> registerStatus(member.accessToken(), "fid-9908")));

        assertThat(statuses).doesNotContain(500);
        assertThat(statuses.get(0)).isEqualTo(204);

        // 등록이 먼저 끝났으면 로그아웃이 그것까지 지운다. 로그아웃이 먼저면 등록이 LOGGED_OUT이다.
        // 어느 차례든 **로그아웃한 뒤에 기기가 남아 있으면 안 된다** (app R13 ①)
        assertThat(deviceRepository.findByInstallationId("fid-9908"))
                .describedAs("로그아웃했는데 기기가 남으면 알림이 계속 온다. 상태들: %s", statuses)
                .isEmpty();
    }

    private void register(String token, String installationId) {
        assertThat(registerStatus(token, installationId)).isIn(200, 201);
    }

    private int registerStatus(String token, String installationId) {
        return client.post()
                .uri("/api/v1/members/me/devices")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("installationId", installationId, "platform", "ANDROID"))
                .exchange()
                .returnResult(String.class)
                .getStatus()
                .value();
    }

    private int unregisterStatus(String installationId) {
        return client.post()
                .uri("/api/v1/devices/unregister")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("installationId", installationId))
                .exchange()
                .returnResult(String.class)
                .getStatus()
                .value();
    }

    private int logoutStatus(String token) {
        return client.post()
                .uri("/api/v1/auth/logout")
                .headers(headers -> bearer(headers, token))
                .exchange()
                .returnResult(String.class)
                .getStatus()
                .value();
    }

    private int refreshStatus(String refreshToken) {
        return client.post()
                .uri("/api/v1/auth/token")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("refreshToken", refreshToken))
                .exchange()
                .returnResult(String.class)
                .getStatus()
                .value();
    }

    private List<Callable<Integer>> repeat(int count, Callable<Integer> action) {
        List<Callable<Integer>> actions = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            actions.add(action);
        }
        return actions;
    }

    private List<Integer> inParallel(List<Callable<Integer>> actions) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(actions.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (Callable<Integer> action : actions) {
            futures.add(pool.submit(() -> {
                start.await();
                return action.call();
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
}
