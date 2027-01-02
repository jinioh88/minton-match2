package com.minton.match.meetup;

import static com.minton.match.support.Api.bearer;
import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.support.Api;
import com.minton.match.support.IntegrationTest;
import com.minton.match.support.SqlRecorder;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.minton.match.meetup.domain.RemovalReason;
import com.minton.match.meetup.service.ApplicationService;
import com.minton.match.meetup.service.MeetupService;
import com.minton.match.meetup.service.MeetupUpdateCommand;
import com.minton.match.meetup.service.ParticipationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * 인원과 상태를 바꾸는 요청은 <b>그 트랜잭션의 첫 조회가 잠금</b>이어야 한다.
 *
 * <p>MySQL의 기본 격리 수준({@code REPEATABLE READ})에서는 첫 조회가 스냅숏을 정한다. 먼저 무언가를 읽고
 * 나서 글을 잠그면, 잠근 뒤에 세는 인원도 읽어 둔 엔티티의 상태도 <b>잠그기 전 시점</b>을 본다. 그래서 동시에
 * 승인하면 정원을 넘는다.
 *
 * <p>2027-01-01에 공통 세션이 실제로 재현했다: 정원 1에 승인 두 건을 0~20밀리초 차이로 보내면 73번 중 4번
 * 참가자가 2명이 됐다. <b>같은 순간에 출발시키는 동시 요청 테스트로는 잡히지 않는다</b> — 모두 잠금 경합으로
 * 밀려나 새 트랜잭션에서 다시 하고, 그때는 스냅숏도 새로 잡히기 때문이다. 그래서 순서 자체를 확인한다.
 */
@IntegrationTest
class LockOrderTest {

    @Autowired
    private RestTestClient client;

    @Autowired
    private ApplicationService applicationService;

    @Autowired
    private MeetupService meetupService;

    @Autowired
    private ParticipationService participationService;

    @Test
    @DisplayName("신청은 글 잠금부터 한다")
    void apply() {
        String hostToken = Api.signUpActive(client, "kakao-9201", "잠금순서주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-9202", "잠금순서신청").accessToken();

        assertFirstStatementLocks(() -> client.post()
                .uri("/api/v1/meetups/{id}/applications", meetupId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .exchange()
                .expectStatus()
                .isCreated());
    }

    @Test
    @DisplayName("승인은 글 잠금부터 한다")
    void approve() {
        Api.Json host = Api.signUpActive(client, "kakao-9203", "잠금승인주최");
        Long meetupId = Meetups.create(client, host.accessToken(), request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-9204", "잠금승인신청").accessToken();
        Long applicationId = Meetups.apply(client, token, meetupId);

        // 서비스를 직접 부른다. 컨트롤러가 트랜잭션 밖에서 먼저 얻는 글 번호 조회를 빼고
        // 승인 트랜잭션만 보려는 것이다
        assertFirstStatementLocks(() -> applicationService.approve(host.memberId(), applicationId, meetupId));
    }

    @Test
    @DisplayName("거절은 글 잠금부터 한다")
    void reject() {
        Api.Json host = Api.signUpActive(client, "kakao-9205", "잠금거절주최");
        Long meetupId = Meetups.create(client, host.accessToken(), request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-9206", "잠금거절신청").accessToken();
        Long applicationId = Meetups.apply(client, token, meetupId);

        assertFirstStatementLocks(() -> applicationService.reject(host.memberId(), applicationId, meetupId));
    }

    @Test
    @DisplayName("신청 취소는 글 잠금부터 한다")
    void cancelApplication() {
        String hostToken = Api.signUpActive(client, "kakao-9207", "잠금신청취소주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-9208", "잠금신청취소").accessToken();
        Meetups.apply(client, token, meetupId);

        assertFirstStatementLocks(() -> client.delete()
                .uri("/api/v1/meetups/{id}/applications/me", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isNoContent());
    }

    @Test
    @DisplayName("참가 취소는 글 잠금부터 한다")
    void cancelParticipation() {
        String hostToken = Api.signUpActive(client, "kakao-9209", "잠금참가취소주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        String token = Api.signUpActive(client, "kakao-9210", "잠금참가취소").accessToken();
        Meetups.join(client, hostToken, token, meetupId);

        assertFirstStatementLocks(() -> client.delete()
                .uri("/api/v1/meetups/{id}/participants/me", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk());
    }

    @Test
    @DisplayName("마감과 글 취소는 글 잠금부터 한다")
    void closeAndCancel() {
        String hostToken = Api.signUpActive(client, "kakao-9211", "잠금마감주최").accessToken();
        Long closing = Meetups.create(client, hostToken, request -> request.put("areaCode", "11545"));
        Long canceling = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", "11545");
            request.put("placeName", "잠금취소체육관");
        });

        assertFirstStatementLocks(() -> client.post()
                .uri("/api/v1/meetups/{id}/close", closing)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk());

        assertFirstStatementLocks(() -> client.post()
                .uri("/api/v1/meetups/{id}/cancel", canceling)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk());
    }

    @Test
    @DisplayName("글 수정은 글 잠금부터 한다")
    void update() {
        Api.Json host = Api.signUpActive(client, "kakao-9213", "잠금수정주최");
        Long meetupId = Meetups.create(client, host.accessToken(), request -> {
            request.put("areaCode", "11545");
            request.put("placeName", "잠금수정체육관");
        });

        MeetupUpdateCommand command = new MeetupUpdateCommand(
                0, null, null, null, null, "잠금수정한체육관", null, null, null, null, null, null);
        assertFirstStatementLocks(() -> meetupService.update(host.memberId(), meetupId, command));
    }

    @Test
    @DisplayName("내보내기는 글 잠금부터 한다")
    void removeParticipant() {
        Api.Json host = Api.signUpActive(client, "kakao-9214", "잠금내보내주최");
        Long meetupId = Meetups.create(client, host.accessToken(), request -> {
            request.put("areaCode", "11545");
            request.put("placeName", "잠금내보내체육관");
        });
        String token = Api.signUpActive(client, "kakao-9215", "잠금내보내대상").accessToken();
        Meetups.join(client, host.accessToken(), token, meetupId);
        Long participantId = firstParticipantId(meetupId, host.accessToken());

        // 승인·거절과 같이 서비스를 직접 부른다. 컨트롤러가 트랜잭션 밖에서 먼저 얻는 글 번호 조회를 빼고
        // 내보내기 트랜잭션만 보려는 것이다
        assertFirstStatementLocks(() -> participationService.remove(
                host.memberId(), meetupId, participantId, RemovalReason.OTHER));
    }

    private Long firstParticipantId(Long meetupId, String hostToken) {
        List<?> participants = client.get()
                .uri("/api/v1/meetups/{id}/participants", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(List.class)
                .returnResult()
                .getResponseBody();
        Map<?, ?> participant = (Map<?, ?>) participants.getFirst();
        return Long.valueOf(String.valueOf(participant.get("participantId")));
    }

    /**
     * 요청이 보낸 첫 SQL이 <b>모집 글만 잠그는 조회</b>인지 본다.
     *
     * <p>두 가지를 본다.
     *
     * <ol>
     *   <li>{@code for update}가 있을 것 — 잠그지 않고 읽으면 그 시점으로 스냅숏이 굳는다
     *   <li>다른 테이블과 이어 붙이지 않을 것 — 이어 붙이면 그쪽은 <b>잠금 없이</b> 읽게 되고
     *       ({@code for update of m1_0}), 그 읽기가 스냅숏을 정한다. 잠금은 성공해도 인원은 옛 값이다
     * </ol>
     *
     * <p>두 번째는 2027-01-01에 공통 세션이 찾았다. 신청 번호로 글을 타고 들어가 잠그면 SQL이
     * {@code from application join meetup ... for update of m1_0}이 되어 틈이 남는다.
     *
     * <p>승인과 거절은 컨트롤러가 트랜잭션 밖에서 글 번호를 먼저 얻으므로, 여기서는 <b>서비스를 직접 불러</b>
     * 승인 트랜잭션만 본다. 건너뛰는 규칙을 두면 그 조회가 트랜잭션 안으로 들어와도 통과하기 때문이다.
     */
    private void assertFirstStatementLocks(Runnable request) {
        SqlRecorder.start();
        try {
            request.run();
        } finally {
            List<String> statements = SqlRecorder.stop();
            assertThat(statements).describedAs("오간 SQL이 없다").isNotEmpty();
            String first = statements.getFirst().toLowerCase();
            assertThat(first)
                    .describedAs(
                            "첫 조회가 잠금이어야 한다. 먼저 읽으면 그 시점으로 스냅숏이 굳어 뒤의 조회가 옛 값을 본다.%n실제 첫 조회: %s",
                            statements.getFirst())
                    .contains("for update");
            assertThat(first)
                    .describedAs(
                            "첫 조회는 잠그는 테이블 하나만 읽어야 한다. 이어 붙인 테이블은 잠금 없이 읽혀 그 읽기가"
                                    + " 스냅숏을 정한다.%n실제 첫 조회: %s",
                            statements.getFirst())
                    .doesNotContain(" join ");
        }
    }

}
