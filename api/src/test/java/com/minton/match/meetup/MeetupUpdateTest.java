package com.minton.match.meetup;

import static com.minton.match.support.Api.bearer;
import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.support.Api;
import com.minton.match.support.FixedClockConfiguration;
import com.minton.match.support.IntegrationTest;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * 모집 글 수정 (S11의 나머지, T61~T65).
 *
 * <p>테스트를 한 동네(송파구)에 모은다. 목록 테스트가 동네로 걸러 개수를 재기 때문에 같은 동네를 쓰면 서로 깨진다.
 */
@IntegrationTest
class MeetupUpdateTest {

    private static final String AREA = "11710";

    @Autowired
    private RestTestClient client;

    @Autowired
    private FixedClockConfiguration.MutableClock clock;

    @AfterEach
    void resetClock() {
        clock.set(FixedClockConfiguration.FIXED_NOW);
    }

    @Test
    @DisplayName("주최자에게만 확보한 인원이 보이고, 처음 올린 글의 판은 0이다")
    void versionAndReservedMembers() {
        String hostToken = Api.signUpActive(client, "kakao-9401", "수정주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put("reservedMembers", List.of(Map.of("skillLevel", "C", "count", 2)));
        });

        detail(meetupId, hostToken)
                .jsonPath("$.version")
                .isEqualTo(0)
                .jsonPath("$.reservedMembers[0].skillLevel")
                .isEqualTo("C")
                .jsonPath("$.reservedMembers[0].count")
                .isEqualTo(2);

        // 주최자가 아닌 사람에게는 항목 자체가 없다. 급수 구성에서 빼면 참가자의 급수를 알 수 있기 때문이다
        String other = Api.signUpActive(client, "kakao-9402", "수정남").accessToken();
        detail(meetupId, other).jsonPath("$.reservedMembers").doesNotExist().jsonPath("$.version").isEqualTo(0);
        detail(meetupId, null).jsonPath("$.reservedMembers").doesNotExist();
    }

    @Test
    @DisplayName("보낸 항목만 바뀌고 판이 하나 오른다")
    void updatesOnlySentFields() {
        String hostToken = Api.signUpActive(client, "kakao-9403", "부분수정").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put("feeWon", 8000);
            request.put("description", "처음 설명");
        });

        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("placeName", "송파구민체육관");
        })
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.version")
                .isEqualTo(1)
                .jsonPath("$.placeName")
                .isEqualTo("송파구민체육관")
                // 보내지 않은 항목은 그대로다
                .jsonPath("$.feeWon")
                .isEqualTo(8000)
                .jsonPath("$.description")
                .isEqualTo("처음 설명");
    }

    @Test
    @DisplayName("참가비와 설명은 null을 보내 지운다")
    void clearsNullableFields() {
        String hostToken = Api.signUpActive(client, "kakao-9404", "비우기").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put("feeWon", 8000);
            request.put("description", "지울 설명");
        });

        Map<String, Object> body = new HashMap<>();
        body.put("version", 0);
        body.put("feeWon", null);
        body.put("description", null);
        client.patch()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                // 적지 않은 것이 되어 항목 자체가 빠진다. `0`(무료)과 다르다 (D21)
                .jsonPath("$.feeWon")
                .doesNotExist()
                .jsonPath("$.description")
                .doesNotExist();
    }

    @Test
    @DisplayName("바꿀 항목을 보내지 않으면 400이다")
    void rejectsEmptyUpdate() {
        String hostToken = Api.signUpActive(client, "kakao-9405", "빈수정요청").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", AREA));

        update(meetupId, hostToken, body -> body.put("version", 0))
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("INVALID_REQUEST");
    }

    @Test
    @DisplayName("바꾼 것이 없으면 판을 올리지 않고 200이다")
    void sameContentDoesNotBumpVersion() {
        String hostToken = Api.signUpActive(client, "kakao-9406", "같은내용").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", AREA));

        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("placeName", "은평구민체육관"); // 기준 요청과 같은 값
        })
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.version")
                .isEqualTo(0);
    }

    @Test
    @DisplayName("답을 놓치고 같은 내용을 다시 보내면 판이 어긋나도 200이다")
    void staleVersionWithSameContentSucceeds() {
        String hostToken = Api.signUpActive(client, "kakao-9407", "재시도").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", AREA));

        // 저장은 됐는데 답을 받지 못했다고 치고
        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("placeName", "송파체육관");
        })
                .expectStatus()
                .isOk();

        // 같은 요청을 옛 판으로 다시 보낸다
        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("placeName", "송파체육관");
        })
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.version")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("구간을 더한 수정을 다시 보내면 slotId가 없어도 200이다")
    void staleVersionWithAddedSlotSucceeds() {
        String hostToken = Api.signUpActive(client, "kakao-9408", "구간재시도").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", AREA));
        Long slotId = firstSlotId(meetupId, hostToken);

        List<Map<String, Object>> slots = List.of(
                slot(slotId, "BEGINNER", "D", 4), slot(null, "C", "B", 2));
        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("slots", slots);
        })
                .expectStatus()
                .isOk();

        // 서버에는 이미 번호가 생겼지만 다시 보내는 구간에는 번호가 없다. 급수 범위와 인원으로 견준다
        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("slots", slots);
        })
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.version")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("판이 어긋나고 값도 다르면 409와 지금 상세가 온다")
    void versionMismatchReturnsCurrentDetail() {
        String hostToken = Api.signUpActive(client, "kakao-9409", "판어긋남").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", AREA));

        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("placeName", "먼저 고친 장소");
        })
                .expectStatus()
                .isOk();

        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("placeName", "나중에 고친 장소");
        })
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_VERSION_MISMATCH")
                // 화면이 다시 채울 수 있도록 지금 상세가 함께 온다
                .jsonPath("$.meetup.placeName")
                .isEqualTo("먼저 고친 장소")
                .jsonPath("$.meetup.version")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("slotId로 구간을 고치면 번호가 유지된다")
    void keepsSlotIdWhenChanged() {
        String hostToken = Api.signUpActive(client, "kakao-9410", "구간수정").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", AREA));
        Long slotId = firstSlotId(meetupId, hostToken);

        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("slots", List.of(slot(slotId, "BEGINNER", "C", 6)));
        })
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.slots[0].slotId")
                .isEqualTo(slotId)
                .jsonPath("$.slots[0].capacity")
                .isEqualTo(6)
                .jsonPath("$.slots[0].label")
                .isEqualTo("C~초심");
    }

    @Test
    @DisplayName("기다리는 신청자가 있는 구간은 지울 수 없고 문구에 급수가 들어간다")
    void cannotRemoveSlotWithPendingApplicant() {
        String hostToken = Api.signUpActive(client, "kakao-9411", "구간삭제주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put(
                    "slots",
                    List.of(
                            Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 4),
                            Map.of("minSkillLevel", "C", "maxSkillLevel", "B", "capacity", 2)));
        });
        String applicant = Api.signUpActive(client, "kakao-9412", "C급신청", "MALE", "C").accessToken();
        Meetups.apply(client, applicant, meetupId);

        Long keepId = slotIdOf(meetupId, hostToken, "B~C");
        Long beginnerId = slotIdOf(meetupId, hostToken, "D~초심");
        assertThat(keepId).isNotNull();

        // C~B 구간을 빼려고 한다. 그 구간에 기다리는 신청자가 있다
        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("slots", List.of(slot(beginnerId, "BEGINNER", "D", 4)));
        })
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("SLOT_IN_USE")
                .jsonPath("$.message")
                .isEqualTo("기다리는 신청자 가운데 C 급수가 있어요. 신청을 먼저 처리해 주세요");
    }

    @Test
    @DisplayName("승인한 사람보다 인원을 적게 줄일 수 없다")
    void cannotShrinkBelowTaken() {
        String hostToken = Api.signUpActive(client, "kakao-9413", "인원축소").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put("slots", List.of(Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 3)));
        });
        String one = Api.signUpActive(client, "kakao-9414", "참가하나").accessToken();
        String two = Api.signUpActive(client, "kakao-9415", "참가둘").accessToken();
        Meetups.join(client, hostToken, one, meetupId);
        Meetups.join(client, hostToken, two, meetupId);
        Long slotId = firstSlotId(meetupId, hostToken);

        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("slots", List.of(slot(slotId, "BEGINNER", "D", 1)));
        })
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("SLOT_CAPACITY_BELOW_TAKEN")
                .jsonPath("$.message")
                .isEqualTo("이미 2명을 승인해 2명보다 줄일 수 없어요");

        // 승인한 수와 같게는 줄일 수 있다
        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("slots", List.of(slot(slotId, "BEGINNER", "D", 2)));
        })
                .expectStatus()
                .isOk();
    }

    @Test
    @DisplayName("참가자가 벗어나게 급수 범위를 좁힐 수 없다")
    void cannotNarrowRangeExcludingParticipant() {
        String hostToken = Api.signUpActive(client, "kakao-9416", "범위축소").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put("slots", List.of(Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "C", "capacity", 4)));
        });
        String member = Api.signUpActive(client, "kakao-9417", "초심참가", "MALE", "BEGINNER").accessToken();
        Meetups.join(client, hostToken, member, meetupId);
        Long slotId = firstSlotId(meetupId, hostToken);

        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("slots", List.of(slot(slotId, "D", "C", 4)));
        })
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("SLOT_RANGE_EXCLUDES_MEMBERS")
                .jsonPath("$.message")
                .isEqualTo("참가자 가운데 초심 급수가 있어 이 구간을 좁힐 수 없어요");
    }

    @Test
    @DisplayName("신청자가 벗어나게 성별 조건을 좁힐 수 없다")
    void cannotNarrowGenderCondition() {
        String hostToken = Api.signUpActive(client, "kakao-9418", "성별조건").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", AREA));
        String female =
                Api.signUpActive(client, "kakao-9419", "여성신청", "FEMALE", "D").accessToken();
        Meetups.apply(client, female, meetupId);

        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("genderCondition", "MALE_ONLY");
        })
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("GENDER_CONDITION_EXCLUDES_MEMBERS");
    }

    @Test
    @DisplayName("거절된 신청만 남은 구간은 없애고, 그 신청의 구간은 계속 읽힌다")
    void hidesSlotReferencedByPastRecords() {
        String hostToken = Api.signUpActive(client, "kakao-9420", "감춘구간").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put(
                    "slots",
                    List.of(
                            Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 4),
                            Map.of("minSkillLevel", "C", "maxSkillLevel", "B", "capacity", 2)));
        });
        Api.Json applicant = Api.signUpActive(client, "kakao-9421", "거절된신청", "MALE", "C");
        Long applicationId = Meetups.apply(client, applicant.accessToken(), meetupId);
        client.post()
                .uri("/api/v1/applications/{id}/reject", applicationId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk();

        Long beginnerId = slotIdOf(meetupId, hostToken, "D~초심");
        Long rejectedSlotId = slotIdOf(meetupId, hostToken, "B~C");

        // 기다리는 신청자가 없으므로 지울 수 있다
        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("slots", List.of(slot(beginnerId, "BEGINNER", "D", 4)));
        })
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.slots.length()")
                .isEqualTo(1);

        // 거절된 신청은 감춘 구간을 계속 가리킨다. 상세의 slots에는 없는 번호다
        detail(meetupId, applicant.accessToken())
                .jsonPath("$.myApplication.slot.slotId")
                .isEqualTo(rejectedSlotId)
                // 거르는 식이 늘 비는 것이 아님을 먼저 보인다. 남은 구간은 같은 식으로 찾힌다
                .jsonPath("$.slots[?(@.slotId == %d)]".formatted(beginnerId))
                .exists()
                .jsonPath("$.slots[?(@.slotId == %d)]".formatted(rejectedSlotId))
                .doesNotExist();
    }

    @Test
    @DisplayName("마감한 글은 고쳐도 OPEN으로 돌아가지 않는다")
    void closedMeetupStaysClosed() {
        String hostToken = Api.signUpActive(client, "kakao-9422", "마감수정").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", AREA));
        client.post()
                .uri("/api/v1/meetups/{id}/close", meetupId)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk();

        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("placeName", "마감 뒤 고친 장소");
        })
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo("CLOSED")
                .jsonPath("$.placeName")
                .isEqualTo("마감 뒤 고친 장소");
    }

    @Test
    @DisplayName("취소한 글과 시작한 모임은 고칠 수 없다")
    void cannotEditCanceledOrStarted() {
        String hostToken = Api.signUpActive(client, "kakao-9423", "취소수정").accessToken();
        Long canceled = Meetups.create(client, hostToken, request -> request.put("areaCode", AREA));
        client.post()
                .uri("/api/v1/meetups/{id}/cancel", canceled)
                .headers(headers -> bearer(headers, hostToken))
                .exchange()
                .expectStatus()
                .isOk();
        update(canceled, hostToken, body -> {
            body.put("version", 0);
            body.put("placeName", "취소된 글");
        })
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_CANCELED");

        Api.Json host = Api.signUpActive(client, "kakao-9424", "시작수정");
        Long started = Meetups.create(client, host.accessToken(), request -> request.put("areaCode", AREA));
        clock.set(Instant.parse("2026-12-30T05:00:00Z"));
        String token = Api.refresh(client, host.refreshToken()).accessToken();
        update(started, token, body -> {
            body.put("version", 0);
            body.put("placeName", "시작한 모임");
        })
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_ALREADY_STARTED");
    }

    @Test
    @DisplayName("주최자가 아니면 고칠 수 없다")
    void onlyHostCanEdit() {
        String hostToken = Api.signUpActive(client, "kakao-9425", "수정권한주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", AREA));
        String other = Api.signUpActive(client, "kakao-9426", "수정권한회원").accessToken();

        update(meetupId, other, body -> {
            body.put("version", 0);
            body.put("placeName", "남의 글");
        })
                .expectStatus()
                .isForbidden()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("NOT_HOST");
    }

    @Test
    @DisplayName("같은 시각·동네·장소에 내 다른 글이 있으면 고칠 수 없다")
    void cannotDuplicateAnotherOwnMeetup() {
        String hostToken = Api.signUpActive(client, "kakao-9427", "중복수정").accessToken();
        Long first = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put("placeName", "먼저 올린 체육관");
        });
        Long second = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put("placeName", "나중에 올린 체육관");
        });

        update(second, hostToken, body -> {
            body.put("version", 0);
            body.put("placeName", "먼저 올린 체육관");
        })
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_DUPLICATED")
                .jsonPath("$.meetupId")
                .isEqualTo(first);
    }

    @Test
    @DisplayName("신청한 뒤 바뀐 항목이 보이고, 원래대로 돌리면 사라진다")
    void changedSinceApplied() {
        String hostToken = Api.signUpActive(client, "kakao-9428", "변경표시주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put("feeWon", 8000);
        });
        String applicant = Api.signUpActive(client, "kakao-9429", "변경표시신청").accessToken();
        Meetups.apply(client, applicant, meetupId);

        // 신청할 때의 값이 그대로 들어 있고 아직 바뀐 것이 없다
        detail(meetupId, applicant)
                .jsonPath("$.myApplication.appliedSnapshot.placeName")
                .isEqualTo("은평구민체육관")
                .jsonPath("$.myApplication.appliedSnapshot.feeWon")
                .isEqualTo(8000)
                .jsonPath("$.myApplication.changedSinceApplied")
                .isEqualTo(List.of());

        // 일시와 참가비를 바꾼다
        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("startAt", "2026-12-30T06:00:00Z");
            body.put("endAt", "2026-12-30T09:00:00Z");
            body.put("feeWon", 10000);
        })
                .expectStatus()
                .isOk();

        detail(meetupId, applicant)
                .jsonPath("$.myApplication.changedSinceApplied")
                .isEqualTo(List.of("START_AT", "END_AT", "FEE_WON"))
                // `전` 값은 신청할 때의 것 그대로다
                .jsonPath("$.myApplication.appliedSnapshot.startAt")
                .isEqualTo("2026-12-30T05:00:00Z");

        // 원래대로 돌리면 아무것도 바뀌지 않은 것이 된다 (N15)
        update(meetupId, hostToken, body -> {
            body.put("version", 1);
            body.put("startAt", "2026-12-30T05:00:00Z");
            body.put("endAt", "2026-12-30T08:00:00Z");
            body.put("feeWon", 8000);
        })
                .expectStatus()
                .isOk();

        detail(meetupId, applicant)
                .jsonPath("$.myApplication.changedSinceApplied")
                .isEqualTo(List.of());
    }

    @Test
    @DisplayName("참가가 끝나면 바뀐 항목을 채우지 않는다")
    void noChangedFieldsAfterParticipationEnded() {
        String hostToken = Api.signUpActive(client, "kakao-9430", "끝난참가주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", AREA));
        String member = Api.signUpActive(client, "kakao-9431", "끝난참가회원").accessToken();
        Meetups.join(client, hostToken, member, meetupId);

        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("placeName", "바뀐 체육관");
        })
                .expectStatus()
                .isOk();

        // 참가 중일 때는 보인다
        detail(meetupId, member)
                .jsonPath("$.myApplication.changedSinceApplied")
                .isEqualTo(List.of("PLACE_NAME"));

        client.delete()
                .uri("/api/v1/meetups/{id}/participants/me", meetupId)
                .headers(headers -> bearer(headers, member))
                .exchange()
                .expectStatus()
                .isOk();

        // 취소한 뒤에는 신청이 APPROVED로 남아 있어도 비어 있다 (D62)
        detail(meetupId, member)
                .jsonPath("$.myApplication.status")
                .isEqualTo("APPROVED")
                .jsonPath("$.myApplication.changedSinceApplied")
                .isEqualTo(List.of());
    }

    @Test
    @DisplayName("일시가 바뀌면 늦은 취소로 기록하지 않는다")
    void lateCancellationExempt() {
        String hostToken = Api.signUpActive(client, "kakao-9432", "예외주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", AREA));
        Api.Json before = Api.signUpActive(client, "kakao-9433", "바뀌기전신청");
        Meetups.join(client, hostToken, before.accessToken(), meetupId);

        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("startAt", "2026-12-30T06:00:00Z");
            body.put("endAt", "2026-12-30T09:00:00Z");
        })
                .expectStatus()
                .isOk();

        // 바뀐 뒤에 신청한 사람에게는 예외가 없다 (N10)
        Api.Json after = Api.signUpActive(client, "kakao-9434", "바뀐뒤신청");
        Meetups.join(client, hostToken, after.accessToken(), meetupId);

        detail(meetupId, before.accessToken())
                .jsonPath("$.myParticipation.lateCancellationExempt")
                .isEqualTo(true);
        detail(meetupId, after.accessToken())
                .jsonPath("$.myParticipation.lateCancellationExempt")
                .isEqualTo(false);

        // 시작 1시간 전에 취소해도 늦은 취소로 기록되지 않는다
        clock.set(Instant.parse("2026-12-30T05:00:00Z"));
        String beforeToken = Api.refresh(client, before.refreshToken()).accessToken();
        client.delete()
                .uri("/api/v1/meetups/{id}/participants/me", meetupId)
                .headers(headers -> bearer(headers, beforeToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.lateCancellation")
                .isEqualTo(false);

        // 바뀐 뒤에 신청한 사람은 그대로 늦은 취소다
        String afterToken = Api.refresh(client, after.refreshToken()).accessToken();
        client.delete()
                .uri("/api/v1/meetups/{id}/participants/me", meetupId)
                .headers(headers -> bearer(headers, afterToken))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.lateCancellation")
                .isEqualTo(true);
    }

    @Test
    @DisplayName("참가비만 바뀐 모임은 늦은 취소 예외가 아니다")
    void feeOnlyIsNotExempt() {
        String hostToken = Api.signUpActive(client, "kakao-9435", "참가비예외주최").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put("feeWon", 8000);
        });
        String member = Api.signUpActive(client, "kakao-9436", "참가비예외회원").accessToken();
        Meetups.join(client, hostToken, member, meetupId);

        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("feeWon", 12000);
        })
                .expectStatus()
                .isOk();

        detail(meetupId, member)
                // 화면에는 바뀐 것으로 보이지만
                .jsonPath("$.myApplication.changedSinceApplied")
                .isEqualTo(List.of("FEE_WON"))
                // 늦은 취소 예외는 아니다
                .jsonPath("$.myParticipation.lateCancellationExempt")
                .isEqualTo(false);
    }

    @Test
    @DisplayName("구간 하나를 둘로 쪼갠다. 새 구간이 앞에 와도 된다")
    void splitsSlotWithNewSlotFirst() {
        String hostToken = Api.signUpActive(client, "kakao-9437", "구간쪼개기").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put("slots", List.of(Map.of("minSkillLevel", "B", "maxSkillLevel", "A", "capacity", 3)));
        });
        Long slotId = firstSlotId(meetupId, hostToken);

        // 새 A~A가 먼저 오고 기존 구간을 B~B로 좁힌다. 화면이 높은 급수를 먼저 보여주므로 이 차례가 나온다.
        // 기존 구간을 좁히기 전에 새 구간을 더하면 아직 B~A와 겹쳐 500이 났다 (공통 세션이 찾음)
        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("slots", List.of(slot(null, "A", "A", 1), slot(slotId, "B", "B", 2)));
        })
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.slots.length()")
                .isEqualTo(2)
                .jsonPath("$.slots[0].label")
                .isEqualTo("A")
                .jsonPath("$.slots[1].label")
                .isEqualTo("B");

        // 반대 차례도 된다
        String otherToken = Api.signUpActive(client, "kakao-9438", "구간쪼개기둘").accessToken();
        Long other = Meetups.create(client, otherToken, request -> {
            request.put("areaCode", AREA);
            request.put("placeName", "쪼개기체육관");
            request.put("slots", List.of(Map.of("minSkillLevel", "B", "maxSkillLevel", "A", "capacity", 3)));
        });
        Long otherSlotId = firstSlotId(other, otherToken);
        update(other, otherToken, body -> {
            body.put("version", 0);
            body.put("slots", List.of(slot(otherSlotId, "B", "B", 2), slot(null, "A", "A", 1)));
        })
                .expectStatus()
                .isOk();
    }

    @Test
    @DisplayName("그사이 지워진 구간이 든 옛 판은 409다")
    void staleVersionWithRemovedSlot() {
        String hostToken = Api.signUpActive(client, "kakao-9439", "지워진구간").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> {
            request.put("areaCode", AREA);
            request.put(
                    "slots",
                    List.of(
                            Map.of("minSkillLevel", "BEGINNER", "maxSkillLevel", "D", "capacity", 4),
                            Map.of("minSkillLevel", "C", "maxSkillLevel", "B", "capacity", 2)));
        });
        Long beginnerId = slotIdOf(meetupId, hostToken, "D~초심");
        Long removedId = slotIdOf(meetupId, hostToken, "B~C");

        // 기기 1이 C~B 구간을 지운다
        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("slots", List.of(slot(beginnerId, "BEGINNER", "D", 4)));
        })
                .expectStatus()
                .isOk();

        // 기기 2가 옛 판으로 지워진 구간을 보낸다. 화면이 지금 글로 다시 채울 수 있어야 하므로
        // `없는 구간`(400)이 아니라 판 어긋남(409)이어야 한다
        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("slots", List.of(slot(beginnerId, "BEGINNER", "D", 4), slot(removedId, "C", "B", 2)));
        })
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("MEETUP_VERSION_MISMATCH")
                .jsonPath("$.meetup.slots.length()")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("판이 맞는데 없는 구간 번호를 보내면 400이다")
    void unknownSlotIdWithCurrentVersion() {
        String hostToken = Api.signUpActive(client, "kakao-9440", "없는구간번호").accessToken();
        Long meetupId = Meetups.create(client, hostToken, request -> request.put("areaCode", AREA));

        update(meetupId, hostToken, body -> {
            body.put("version", 0);
            body.put("slots", List.of(slot(999_999L, "BEGINNER", "D", 4)));
        })
                .expectStatus()
                .isBadRequest()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("SLOT_NOT_FOUND");
    }

    private RestTestClient.ResponseSpec update(
            Long meetupId, String token, java.util.function.Consumer<Map<String, Object>> customizer) {
        Map<String, Object> body = new HashMap<>();
        customizer.accept(body);
        return client.patch()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange();
    }

    private static Map<String, Object> slot(Long slotId, String min, String max, int capacity) {
        Map<String, Object> slot = new HashMap<>();
        if (slotId != null) {
            slot.put("slotId", slotId);
        }
        slot.put("minSkillLevel", min);
        slot.put("maxSkillLevel", max);
        slot.put("capacity", capacity);
        return slot;
    }

    private org.springframework.test.web.servlet.client.RestTestClient.BodyContentSpec detail(
            Long meetupId, String token) {
        return client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> {
                    if (token != null) {
                        bearer(headers, token);
                    }
                })
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody();
    }

    private Long firstSlotId(Long meetupId, String token) {
        return slotIdAt(meetupId, token, 0);
    }

    private Long slotIdAt(Long meetupId, String token, int index) {
        Map<?, ?> body = client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody();
        List<?> slots = (List<?>) body.get("slots");
        Map<?, ?> slot = (Map<?, ?>) slots.get(index);
        return Long.valueOf(String.valueOf(slot.get("slotId")));
    }

    /** 화면에 쓰는 이름으로 구간 번호를 찾는다. 구간은 높은 급수부터 오므로 순서에 기대지 않는다. */
    private Long slotIdOf(Long meetupId, String token, String label) {
        Map<?, ?> body = client.get()
                .uri("/api/v1/meetups/{id}", meetupId)
                .headers(headers -> bearer(headers, token))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody();
        for (Object each : (List<?>) body.get("slots")) {
            Map<?, ?> slot = (Map<?, ?>) each;
            if (label.equals(slot.get("label"))) {
                return Long.valueOf(String.valueOf(slot.get("slotId")));
            }
        }
        return null;
    }
}
