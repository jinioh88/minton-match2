package com.minton.match.notification;

import static com.minton.match.support.Api.bearer;
import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.meetup.Meetups;
import com.minton.match.meetup.domain.SeatAlertJob;
import com.minton.match.meetup.repository.SeatAlertJobRepository;
import com.minton.match.meetup.service.SeatAlertWriter;
import com.minton.match.notification.domain.Notification;
import com.minton.match.notification.domain.NotificationStatus;
import com.minton.match.notification.domain.NotificationType;
import com.minton.match.notification.repository.NotificationRepository;
import com.minton.match.notification.service.NotificationCleanupService;
import com.minton.match.notification.service.NotificationDispatcher;
import com.minton.match.support.Api;
import com.minton.match.support.FixedClockConfiguration;
import com.minton.match.support.IntegrationTest;
import com.minton.match.support.RecordingPushSender;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 빈자리 알림 (S14, T80~T83).
 *
 * <p>자리가 열리는 네 곳(새 글, 참가 취소, 내보내기, 글 수정)이 표시를 남기는지, 받을 사람을 제대로 고르는지,
 * 같은 자리를 두 번 알리지 않는지(N13)를 본다.
 *
 * <p><b>표시를 처리하는 것은 {@link SeatAlertWriter}를 직접 부른다.</b> {@code processPending()}은 남은 표시를
 * 모두 처리하므로, 한 데이터베이스를 함께 쓰는 다른 테스트의 글까지 건드린다. 내 글의 표시만 집어서 돌린다.
 *
 * <p><b>동네는 종로구(11110)로 모은다.</b> {@link Api#signUpActive}가 넣는 선호 동네(11680)를 쓰면, 한
 * 데이터베이스를 함께 쓰는 다른 테스트의 회원까지 받을 사람이 되어 알림이 수백 건 쌓인다. 그러면
 * {@code dispatchDue()}가 한 번에 보는 50건을 넘겨 엉뚱한 테스트가 깨진다 (2027-01-02에 겪음).
 */
@IntegrationTest
@Import(RecordingPushSender.class)
class SeatAlertTest {

    /** 이 테스트의 회원만 선호하는 동네. 받을 사람을 이 테스트 안으로 가둔다. */
    private static final String AREA = "11110";

    @Autowired
    private RestTestClient client;

    @Autowired
    private FixedClockConfiguration.MutableClock clock;

    @Autowired
    private RecordingPushSender.Recorder pushSender;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationDispatcher dispatcher;

    @Autowired
    private SeatAlertJobRepository jobRepository;

    @Autowired
    private SeatAlertWriter writer;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private NotificationCleanupService cleanupService;

    /** 이 테스트가 만든 회원. 끝나고 알림을 지울 때 쓴다. */
    private final List<Long> createdMembers = new ArrayList<>();

    @BeforeEach
    void resetSender() {
        pushSender.reset();
    }

    /**
     * 시계를 돌리고 <b>이 테스트가 남긴 알림을 지운다.</b>
     *
     * <p>빈자리 알림은 조건이 맞는 회원 모두에게 남아 수십 건이 된다. 한 데이터베이스를 함께 쓰는 다른
     * 테스트에서 {@code dispatchDue()}가 한 번에 보는 50건을 그 알림이 채워 버려, <b>엉뚱한 테스트가
     * 깨졌다</b> (2027-01-02). 쌓아 두지 않고 치운다.
     */
    @AfterEach
    void cleanUp() {
        clock.set(FixedClockConfiguration.FIXED_NOW);
        createdMembers.forEach(cleanupService::deleteAllOf);
        createdMembers.clear();
    }

    @Test
    @DisplayName("새 글을 올리면 조건이 맞는 회원에게만 빈자리 알림이 남는다")
    void alertsMatchingMembersOnly() {
        Api.Json host = member("kakao-9971", "빈자리주최", "MALE", "D");
        Api.Json matching = member("kakao-9972", "빈자리대상", "MALE", "D");
        Api.Json otherLevel = member("kakao-9973", "빈자리상급", "MALE", "A");
        Api.Json otherGender = member("kakao-9974", "빈자리여성", "FEMALE", "D");
        Api.Json otherArea = memberIn("kakao-9975", "빈자리타동네", "MALE", "D", "11680");

        Long meetupId = meetup(host.accessToken(), request -> request.put("genderCondition", "MALE_ONLY"));
        process(meetupId);

        assertThat(alertsOf(matching.memberId())).hasSize(1);
        assertThat(alertsOf(matching.memberId()).getFirst().title()).isEqualTo("갈 수 있는 모임에 자리가 있어요");
        assertThat(alertsOf(matching.memberId()).getFirst().body())
                .describedAs("본문은 늘 `일시 · 동네`다 (G8)")
                .isEqualTo("수 12/30 14:00 · 종로구");
        assertThat(alertsOf(host.memberId())).describedAs("내가 올린 글은 알리지 않는다").isEmpty();
        assertThat(alertsOf(otherLevel.memberId()))
                .describedAs("급수가 구간에 들지 않으면 알리지 않는다")
                .isEmpty();
        assertThat(alertsOf(otherGender.memberId()))
                .describedAs("성별 조건에 맞지 않으면 알리지 않는다")
                .isEmpty();
        assertThat(alertsOf(otherArea.memberId()))
                .describedAs("선호 동네가 아니면 알리지 않는다")
                .isEmpty();
    }

    @Test
    @DisplayName("이미 신청했거나 내보내진 사람에게는 알리지 않는다")
    void skipsMembersAlreadyDecided() {
        Api.Json host = member("kakao-9976", "빈제외주최", "MALE", "D");
        Api.Json applied = member("kakao-9977", "빈제외신청중", "MALE", "D");
        Api.Json joined = member("kakao-9978", "빈제외참가중", "MALE", "D");
        Api.Json removed = member("kakao-9979", "빈제외내보냄", "MALE", "D");

        Long meetupId = meetup(host.accessToken(), request -> {});
        markProcessed(meetupId); // 새 글 표시는 건너뛰고, 사람이 붙은 뒤의 자리만 본다

        Meetups.apply(client, applied.accessToken(), meetupId);
        Meetups.join(client, host.accessToken(), joined.accessToken(), meetupId);
        Meetups.join(client, host.accessToken(), removed.accessToken(), meetupId);
        removeParticipant(meetupId, host.accessToken(), "빈제외내보냄");

        process(meetupId);

        assertThat(alertsOf(applied.memberId())).describedAs("승인을 기다리는 사람").isEmpty();
        assertThat(alertsOf(joined.memberId())).describedAs("이미 참가 중인 사람").isEmpty();
        assertThat(alertsOf(removed.memberId()))
                .describedAs("내보내진 사람에게 같은 글의 빈자리를 알리지 않는다")
                .isEmpty();
    }

    @Test
    @DisplayName("자리가 계속 남아 있으면 같은 글을 두 번 알리지 않는다")
    void doesNotAlertTwiceWhileSeatsRemain() {
        Api.Json host = member("kakao-9980", "빈두번주최", "MALE", "D");
        Api.Json receiver = member("kakao-9981", "빈두번대상", "MALE", "D");
        Api.Json filler = member("kakao-9982", "빈두번채움", "MALE", "D");

        Long meetupId = meetup(host.accessToken(), request -> {});
        process(meetupId);
        assertThat(alertsOf(receiver.memberId())).hasSize(1);

        // 넷 가운데 하나만 차고 취소했다. 자리는 내내 남아 있었다
        Meetups.join(client, host.accessToken(), filler.accessToken(), meetupId);
        cancelParticipation(meetupId, filler.accessToken());
        process(meetupId);

        assertThat(alertsOf(receiver.memberId()))
                .describedAs("자리가 계속 남아 있던 글은 다시 알리지 않는다 (N13)")
                .hasSize(1);
    }

    @Test
    @DisplayName("자리가 다 찼다가 다시 열리면 다시 알린다")
    void alertsAgainWhenSeatReopens() {
        Api.Json host = member("kakao-9983", "빈재알림주최", "MALE", "D");
        Api.Json receiver = member("kakao-9984", "빈재알림대상", "MALE", "D");
        Api.Json filler = member("kakao-9985", "빈재알림채움", "MALE", "D");

        Long meetupId = meetup(host.accessToken(), request -> request.put(
                "slots", List.of(Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 1))));
        process(meetupId);
        assertThat(alertsOf(receiver.memberId())).hasSize(1);

        Meetups.join(client, host.accessToken(), filler.accessToken(), meetupId);
        cancelParticipation(meetupId, filler.accessToken());
        process(meetupId);

        assertThat(alertsOf(receiver.memberId()))
                .describedAs("다 찼다가 다시 생긴 자리는 다시 알린다 (N13)")
                .hasSize(2);
    }

    @Test
    @DisplayName("찼던 구간의 정원을 늘리면 다시 알린다")
    void alertsWhenCapacityGrows() {
        Api.Json host = member("kakao-9986", "빈정원주최", "MALE", "D");
        Api.Json receiver = member("kakao-9987", "빈정원대상", "MALE", "D");
        Api.Json filler = member("kakao-9988", "빈정원채움", "MALE", "D");

        Long meetupId = meetup(host.accessToken(), request -> request.put(
                "slots", List.of(Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 1))));
        process(meetupId);
        Meetups.join(client, host.accessToken(), filler.accessToken(), meetupId);

        Long slotId = firstSlotId(meetupId, host.accessToken());
        update(meetupId, host.accessToken(), body -> {
            body.put("version", 0);
            body.put(
                    "slots",
                    List.of(Map.of("slotId", slotId, "minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 3)));
        });
        process(meetupId);

        assertThat(alertsOf(receiver.memberId()))
                .describedAs("정원을 늘려 생긴 자리도 빈자리다 (N11)")
                .hasSize(2);
    }

    @Test
    @DisplayName("마감한 글은 빈자리를 알리지 않는다")
    void doesNotAlertClosedMeetup() {
        Api.Json host = member("kakao-9989", "빈마감주최", "MALE", "D");
        Api.Json receiver = member("kakao-9990", "빈마감대상", "MALE", "D");

        Long meetupId = meetup(host.accessToken(), request -> {});
        client.post()
                .uri("/api/v1/meetups/{id}/close", meetupId)
                .headers(headers -> bearer(headers, host.accessToken()))
                .exchange()
                .expectStatus()
                .isOk();

        process(meetupId);

        assertThat(alertsOf(receiver.memberId()))
                .describedAs("마감한 모임은 자리가 열려도 새 신청을 받을 수 없다 (N11)")
                .isEmpty();
    }

    @Test
    @DisplayName("보낼 때 자리가 다시 차 있으면 보내지 않는다")
    void doesNotSendWhenSeatIsGoneAgain() {
        Api.Json host = member("kakao-9991", "빈사라진주최", "MALE", "D");
        Api.Json receiver = member("kakao-9992", "빈사라진대상", "MALE", "D");
        Api.Json filler = member("kakao-9993", "빈사라진채움", "MALE", "D");
        registerDevice(receiver.accessToken(), "fid-9992");

        Long meetupId = meetup(host.accessToken(), request -> request.put(
                "slots", List.of(Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 1))));
        process(meetupId);
        Notification alert = alertsOf(receiver.memberId()).getFirst();

        // 알림을 보내기 전에 남은 한 자리가 찼다
        Meetups.join(client, host.accessToken(), filler.accessToken(), meetupId);
        dispatcher.dispatchOne(alert.id());

        assertThat(pushSender.countTo("fid-9992"))
                .describedAs("아침에도 자리가 남아 있어야 보낸다 (N7)")
                .isZero();
        assertThat(notificationRepository.findById(alert.id()).orElseThrow().status())
                .isEqualTo(NotificationStatus.SKIPPED);
    }

    @Test
    @DisplayName("빈자리 표시를 동시에 여럿 처리해도 한 사람에게 한 번만 남는다")
    void processesConcurrentlyWithoutDuplicates() throws Exception {
        Api.Json host = member("kakao-9994", "빈동시주최", "MALE", "D");
        Api.Json receiver = member("kakao-9995", "빈동시대상", "MALE", "D");

        Long meetupId = meetup(host.accessToken(), request -> {});
        // 두 번째 표시를 만든다. 정원을 늘리는 수정은 구간을 건드리므로 표시가 남는다 (N11)
        Long slotId = firstSlotId(meetupId, host.accessToken());
        update(meetupId, host.accessToken(), body -> {
            body.put("version", 0);
            body.put(
                    "slots",
                    List.of(Map.of("slotId", slotId, "minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 5)));
        });
        List<Long> jobIds = todoJobIdsOf(meetupId);
        assertThat(jobIds).describedAs("새 글과 수정으로 표시가 둘 남는다").hasSize(2);

        Instant now = clock.instant();
        List<Boolean> results = inParallel(jobIds.size() * 3, index -> {
            try {
                writer.process(jobIds.get(index % jobIds.size()), now);
                return true;
            } catch (RuntimeException e) {
                // 같은 중복 방지 값을 함께 넣으면 한쪽이 되돌려진다. 표시는 다시 처리 대기가 된다
                return false;
            }
        });

        // 되돌려진 표시가 있으면 다시 처리한다. 두 번째에는 중복 방지 값이 걸러 낸다
        for (Long jobId : todoJobIdsOf(meetupId)) {
            writer.process(jobId, now);
        }

        assertThat(results).describedAs("적어도 하나는 끝까지 갔다").contains(true);
        assertThat(alertsOf(receiver.memberId()))
                .describedAs("같은 회원·구간·세대에는 하나만 남는다 (N13)")
                .hasSize(1);
        assertThat(todoJobIdsOf(meetupId)).describedAs("표시가 모두 처리됐다").isEmpty();
    }

    /** 내 글의 아직 처리하지 않은 표시를 처리한다. 다른 테스트의 글은 건드리지 않는다. */
    private void process(Long meetupId) {
        for (Long jobId : todoJobIdsOf(meetupId)) {
            writer.process(jobId, clock.instant());
        }
    }

    /** 표시를 처리하지 않고 처리한 것으로만 표시한다. 그 뒤에 열린 자리만 볼 때 쓴다. */
    private void markProcessed(Long meetupId) {
        for (Long jobId : todoJobIdsOf(meetupId)) {
            // 바꾸는 조회라 트랜잭션이 있어야 한다
            transactionTemplate.executeWithoutResult(status -> jobRepository.claim(jobId, clock.instant()));
        }
    }

    private List<Long> todoJobIdsOf(Long meetupId) {
        return jobRepository.findAll().stream()
                .filter(job -> meetupId.equals(job.meetupId()))
                .filter(job -> job.processedAt() == null)
                .map(SeatAlertJob::id)
                .sorted()
                .toList();
    }

    private List<Notification> alertsOf(Long memberId) {
        return notificationRepository.findAll().stream()
                .filter(each -> each.memberId().equals(memberId))
                .filter(each -> each.type() == NotificationType.SEAT_AVAILABLE)
                .sorted(java.util.Comparator.comparing(Notification::id))
                .toList();
    }

    private Long meetup(String hostToken, Consumer<Map<String, Object>> customizer) {
        return Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put("placeName", "종로체육관" + System.nanoTime() % 1000000);
            customizer.accept(request);
        });
    }

    /** 이 테스트의 동네를 선호하는 회원. */
    private Api.Json member(String providerUserId, String nickname, String gender, String skillLevel) {
        return memberIn(providerUserId, nickname, gender, skillLevel, AREA);
    }

    /** 선호 동네를 정해 가입까지 마친 회원. {@link Api#signUpActive}는 {@code 11680}으로 고정한다. */
    private Api.Json memberIn(
            String providerUserId, String nickname, String gender, String skillLevel, String areaCode) {
        Api.Json signedUp = Api.signUp(client, providerUserId);
        Map<?, ?> completed = client.post()
                .uri("/api/v1/members/me/profile")
                .headers(headers -> bearer(headers, signedUp.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "nickname", nickname,
                        "gender", gender,
                        "skillLevel", skillLevel,
                        "areaCodes", List.of(areaCode)))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody();
        createdMembers.add(signedUp.memberId());
        // 가입 직후 토큰에는 아직 `PROFILE_REQUIRED`가 들어 있다. 프로필을 마친 뒤 받은 것을 쓴다
        return signedUp.withAccessToken(String.valueOf(completed.get("accessToken")));
    }

    private void registerDevice(String token, String installationId) {
        client.post()
                .uri("/api/v1/members/me/devices")
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("installationId", installationId, "platform", "ANDROID"))
                .exchange()
                .expectStatus()
                .isCreated();
    }

    private void update(Long meetupId, String token, Consumer<Map<String, Object>> customizer) {
        Map<String, Object> body = new HashMap<>();
        customizer.accept(body);
        client.patch()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange()
                .expectStatus()
                .isOk();
    }

    private void cancelParticipation(Long meetupId, String token) {
        client.delete()
                .uri("/api/v1/meetups/{id}/participants/me", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk();
    }

    private void removeParticipant(Long meetupId, String hostToken, String nickname) {
        client.post()
                .uri("/api/v1/participants/{id}/remove", participantIdOf(meetupId, hostToken, nickname))
                .headers(headers -> bearer(headers, hostToken))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("reason", "SKILL_MISMATCH"))
                .exchange()
                .expectStatus()
                .isOk();
    }

    /** 참가자 목록에는 회원 번호가 없다 — 주최자에게 보여주는 것은 닉네임이다 (A11). */
    private Long participantIdOf(Long meetupId, String hostToken, String nickname) {
        List<?> participants = client.get()
                .uri("/api/v1/meetups/{id}/participants", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(List.class)
                .returnResult()
                .getResponseBody();
        return participants.stream()
                .map(each -> (Map<?, ?>) each)
                .filter(each -> nickname.equals(each.get("nickname")))
                .map(each -> Long.valueOf(String.valueOf(each.get("participantId"))))
                .findFirst()
                .orElseThrow();
    }

    private Long firstSlotId(Long meetupId, String token) {
        Map<?, ?> detail = client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody();
        List<?> slots = (List<?>) detail.get("slots");
        return Long.valueOf(String.valueOf(((Map<?, ?>) slots.getFirst()).get("slotId")));
    }

    private <T> List<T> inParallel(int count, java.util.function.IntFunction<T> action) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(count);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            int each = index;
            futures.add(pool.submit(() -> {
                start.await();
                return action.apply(each);
            }));
        }
        start.countDown();
        List<T> results = new ArrayList<>();
        for (Future<T> future : futures) {
            results.add(future.get(60, TimeUnit.SECONDS));
        }
        pool.shutdownNow();
        return results;
    }
}
