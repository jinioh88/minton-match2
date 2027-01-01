package com.minton.match.meetup;

import static com.minton.match.support.Api.bearer;
import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.support.Api;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * 신청과 승인의 동시 요청 (T59).
 *
 * <p>이 범위에서 동시 요청이 진짜로 문제되는 곳을 모았다. 모두 <b>모집 글 행을 먼저 잠그는 것</b>으로 막는다. 잠금을 빼면 이 테스트들이 깨진다.
 */
@IntegrationTest
class ApplicationConcurrencyTest {

    private static final int ATTEMPTS = 8;

    @Autowired
    private RestTestClient client;

    @Test
    @DisplayName("정원 1인 구간에 동시에 승인해도 한 명만 들어간다")
    void capacityIsNotExceeded() throws Exception {
        String hostToken = Api.signUpActive(client, "kakao-9101", "정원동시주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11545");
            request.put("slots", List.of(Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 1)));
        });

        List<Long> applications = new ArrayList<>();
        for (int index = 0; index < ATTEMPTS; index++) {
            String token = Api.signUpActive(client, "kakao-911" + index, "정원동시" + index).accessToken();
            applications.add(Meetups.apply(client, token, meetupId));
        }

        List<Integer> statuses = inParallel(applications.stream()
                .map(applicationId -> (Callable<Integer>) () -> approveStatus(hostToken, applicationId))
                .toList());

        assertThat(statuses.stream().filter(status -> status == 200).count())
                .describedAs("정원이 1이므로 한 명만 승인된다")
                .isEqualTo(1);
        assertThat(participantCount(hostToken, meetupId)).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 회원이 동시에 여러 번 신청해도 하나만 들어간다")
    void duplicateApplication() throws Exception {
        String hostToken = Api.signUpActive(client, "kakao-9121", "중복동시주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-9122", "중복동시회원").accessToken();

        List<Integer> statuses = inParallel(repeat(() -> applyStatus(token, meetupId)));

        assertThat(statuses.stream().filter(status -> status == 201).count())
                .describedAs("한 글에 유효한 신청은 회원당 하나다")
                .isEqualTo(1);
        assertThat(applicantCount(hostToken, meetupId)).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 신청을 동시에 승인해도 참가 기록은 하나다")
    void duplicateApproval() throws Exception {
        String hostToken = Api.signUpActive(client, "kakao-9123", "중복승인주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-9124", "중복승인회원").accessToken();
        Long applicationId = Meetups.apply(client, token, meetupId);

        List<Integer> statuses = inParallel(repeat(() -> approveStatus(hostToken, applicationId)));

        assertThat(statuses.stream().filter(status -> status == 200).count())
                .isEqualTo(1);
        assertThat(participantCount(hostToken, meetupId)).isEqualTo(1);
    }

    @Test
    @DisplayName("참가 취소와 승인이 겹쳐도 정원을 넘지 않는다")
    void cancelAndApprove() throws Exception {
        String hostToken = Api.signUpActive(client, "kakao-9125", "취소승인주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11545");
            request.put("slots", List.of(Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 1)));
        });
        String joined = Api.signUpActive(client, "kakao-9126", "취소할회원").accessToken();
        Meetups.join(client, hostToken, joined, meetupId);
        String waiting = Api.signUpActive(client, "kakao-9127", "기다리는회원").accessToken();

        // 자리가 찼을 때는 신청도 막히므로, 취소와 승인을 겹치게 하려면 먼저 취소하고 신청해 둔다
        cancelParticipation(joined, meetupId);
        Long applicationId = Meetups.apply(client, waiting, meetupId);
        Meetups.join(client, hostToken, joined, meetupId);

        List<Callable<Integer>> both = List.of(
                () -> cancelParticipationStatus(joined, meetupId),
                () -> approveStatus(hostToken, applicationId));
        inParallel(both);

        assertThat(participantCount(hostToken, meetupId))
                .describedAs("정원이 1이므로 둘이 동시에 들어갈 수 없다")
                .isLessThanOrEqualTo(1);
    }

    @Test
    @DisplayName("신청 취소와 승인이 겹치면 취소된 신청에 참가가 남지 않는다")
    void cancelApplicationAndApprove() throws Exception {
        String hostToken = Api.signUpActive(client, "kakao-9128", "신청취소승인주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-9129", "신청취소회원").accessToken();
        Long applicationId = Meetups.apply(client, token, meetupId);

        List<Integer> statuses = inParallel(List.of(
                () -> cancelApplicationStatus(token, meetupId), () -> approveStatus(hostToken, applicationId)));

        // 둘 다 성공할 수는 없다. 승인됐으면 참가가 하나, 취소됐으면 참가가 없다
        boolean approved = statuses.get(1) == 200;
        assertThat(participantCount(hostToken, meetupId)).isEqualTo(approved ? 1 : 0);
    }

    @Test
    @DisplayName("글 취소와 승인이 겹치면 취소된 글에 참가가 남지 않는다")
    void cancelMeetupAndApprove() throws Exception {
        String hostToken = Api.signUpActive(client, "kakao-9130", "글취소승인주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-9131", "글취소승인회원").accessToken();
        Long applicationId = Meetups.apply(client, token, meetupId);

        List<Integer> statuses = inParallel(
                List.of(() -> cancelMeetupStatus(hostToken, meetupId), () -> approveStatus(hostToken, applicationId)));

        boolean meetupCanceled = statuses.getFirst() == 200;
        if (meetupCanceled) {
            assertThat(participantCount(hostToken, meetupId))
                    .describedAs("취소된 글에 유효한 참가가 남으면 안 된다")
                    .isEqualTo(0);
        }
    }

    @Test
    @DisplayName("마감·글 취소와 신청이 겹치면 끝난 뒤에 신청이 들어가지 않는다")
    void closeAndApply() throws Exception {
        String hostToken = Api.signUpActive(client, "kakao-9132", "마감신청주최").accessToken();
        Long closing = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-9133", "마감신청회원").accessToken();

        inParallel(List.of(() -> closeStatus(hostToken, closing), () -> applyStatus(token, closing)));

        // 마감 전에 들어온 신청은 남아 있어도 된다(D42). 마감 뒤에 새로 들어가지만 않으면 된다
        int afterClose = applyStatus(token, closing);
        assertThat(afterClose).describedAs("마감된 뒤에는 신청할 수 없다").isEqualTo(409);

        // 글 취소는 기다리는 신청을 남기지 않는다
        Long canceling = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11545");
            request.put("placeName", "취소될체육관");
        });
        String other = Api.signUpActive(client, "kakao-9134", "취소신청회원").accessToken();
        List<Integer> statuses = inParallel(
                List.of(() -> cancelMeetupStatus(hostToken, canceling), () -> applyStatus(other, canceling)));
        if (statuses.getFirst() == 200) {
            assertThat(pendingApplicantCount(hostToken, canceling))
                    .describedAs("취소된 글에 기다리는 신청이 남으면 안 된다")
                    .isEqualTo(0);
        }
    }

    @Test
    @DisplayName("서로 다른 글의 승인이 연결 수보다 많이 몰려도 모두 처리된다")
    void manyApprovalsAcrossMeetups() throws Exception {
        // 연결 풀은 기본 10개다. 승인 하나가 연결을 둘 쥐면 이만큼 몰렸을 때 서로 기다리다 모두 실패할 수 있다.
        // 다만 타이밍에 따라 마르지 않을 수도 있어 이 테스트만으로는 그 결함을 지키지 못한다.
        // 확실하게 지키는 것은 ConnectionUseTest(연결 풀을 하나로 줄여 확인)다.
        // 한 사람이 올릴 수 있는 모집 중인 글은 10개까지라(D30) 주최자를 둘로 나눈다
        int perHost = 6;
        List<String> hostTokens = List.of(
                Api.signUpActive(client, "kakao-9137", "연결몰림주최하나").accessToken(),
                Api.signUpActive(client, "kakao-9138", "연결몰림주최둘").accessToken());

        List<Callable<Integer>> approvals = new ArrayList<>();
        for (int host = 0; host < hostTokens.size(); host++) {
            String hostToken = hostTokens.get(host);
            for (int index = 0; index < perHost; index++) {
                String placeName = "몰림체육관" + host + index;
                Long meetupId = Meetups.create(client, hostToken, request -> {
                    request.put("areaCode", "11545");
                    request.put("placeName", placeName);
                });
                String token = Api.signUpActive(client, "kakao-915" + host + index, "연결몰림" + host + index)
                        .accessToken();
                Long applicationId = Meetups.apply(client, token, meetupId);
                approvals.add(() -> approveStatus(hostToken, applicationId));
            }
        }

        List<Integer> statuses = inParallel(approvals);

        assertThat(statuses)
                .describedAs("서로 다른 글이라 모두 승인돼야 한다")
                .allMatch(status -> status == 200);
    }

    @Test
    @DisplayName("승인과 거절이 겹치면 하나만 성공한다")
    void approveAndReject() throws Exception {
        String hostToken = Api.signUpActive(client, "kakao-9135", "승인거절주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-9136", "승인거절회원").accessToken();
        Long applicationId = Meetups.apply(client, token, meetupId);

        List<Integer> statuses = inParallel(List.of(
                () -> approveStatus(hostToken, applicationId), () -> rejectStatus(hostToken, applicationId)));

        assertThat(statuses.stream().filter(status -> status == 200).count())
                .describedAs("한 신청은 한 번만 처리된다")
                .isEqualTo(1);
        boolean approved = statuses.getFirst() == 200;
        assertThat(participantCount(hostToken, meetupId)).isEqualTo(approved ? 1 : 0);
    }

    private List<Callable<Integer>> repeat(Callable<Integer> action) {
        List<Callable<Integer>> actions = new ArrayList<>(ATTEMPTS);
        for (int index = 0; index < ATTEMPTS; index++) {
            actions.add(action);
        }
        return actions;
    }

    /** 모두 같은 순간에 출발시킨다. 돌아온 상태 코드는 넣은 차례와 같다. */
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

    private int applyStatus(String token, Long meetupId) {
        return client.post()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .exchange()
                .returnResult(String.class)
                .getStatus()
                .value();
    }

    private int approveStatus(String hostToken, Long applicationId) {
        return postStatus(hostToken, "/api/v1/applications/" + applicationId + "/approve");
    }

    private int rejectStatus(String hostToken, Long applicationId) {
        return postStatus(hostToken, "/api/v1/applications/" + applicationId + "/reject");
    }

    private int closeStatus(String hostToken, Long meetupId) {
        return postStatus(hostToken, "/api/v1/meetups/" + meetupId + "/close");
    }

    private int cancelMeetupStatus(String hostToken, Long meetupId) {
        return postStatus(hostToken, "/api/v1/meetups/" + meetupId + "/cancel");
    }

    private int postStatus(String token, String uri) {
        return client.post()
                .uri(uri)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .returnResult(String.class)
                .getStatus()
                .value();
    }

    private int cancelParticipationStatus(String token, Long meetupId) {
        return client.delete()
                .uri("/api/v1/meetups/{id}/participants/me", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .returnResult(String.class)
                .getStatus()
                .value();
    }

    private void cancelParticipation(String token, Long meetupId) {
        assertThat(cancelParticipationStatus(token, meetupId)).isEqualTo(200);
    }

    private int cancelApplicationStatus(String token, Long meetupId) {
        return client.delete()
                .uri("/api/v1/meetups/{id}/applications/me", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .returnResult(String.class)
                .getStatus()
                .value();
    }

    private int participantCount(String hostToken, Long meetupId) {
        return countOf(hostToken, "/api/v1/meetups/" + meetupId + "/participants");
    }

    private int applicantCount(String hostToken, Long meetupId) {
        return countOf(hostToken, "/api/v1/meetups/" + meetupId + "/applications?status=PENDING&status=APPROVED");
    }

    private int pendingApplicantCount(String hostToken, Long meetupId) {
        return countOf(hostToken, "/api/v1/meetups/" + meetupId + "/applications");
    }

    private int countOf(String hostToken, String uri) {
        List<?> body = client.get()
                .uri(uri)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(List.class)
                .returnResult()
                .getResponseBody();
        return body.size();
    }
}
