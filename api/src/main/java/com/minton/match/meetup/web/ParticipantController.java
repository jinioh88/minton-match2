package com.minton.match.meetup.web;

import com.minton.match.common.support.ConcurrencyRetry;
import com.minton.match.common.web.CurrentMember;
import com.minton.match.meetup.service.ParticipantLookup;
import com.minton.match.meetup.service.ParticipationService;
import com.minton.match.meetup.web.dto.ParticipantRemoveRequest;
import com.minton.match.meetup.web.dto.RemovalResultResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 참가 번호로 하는 일 (C11).
 *
 * <p>주소를 참가 밑에 둔 이유는 승인·거절과 같다 — 내보낼 때는 참가 번호만 있으면 되고, 글 번호는 서버가 찾는다. 글 밑
 * ({@link ParticipationController})과 컨트롤러를 나눈 것은 주소 묶음이 달라서다.
 */
@Tag(name = "participation", description = "참가와 참가 취소 (S10), 내보내기 (C11)")
@Validated
@RestController
@RequestMapping("/api/v1/participants")
public class ParticipantController {

    private final ParticipationService participationService;
    private final ParticipantLookup participantLookup;
    private final ConcurrencyRetry concurrencyRetry;

    public ParticipantController(
            ParticipationService participationService,
            ParticipantLookup participantLookup,
            ConcurrencyRetry concurrencyRetry) {
        this.participationService = participationService;
        this.participantLookup = participantLookup;
        this.concurrencyRetry = concurrencyRetry;
    }

    @Operation(
            summary = "참가자 내보내기 (주최자)",
            description = "이유를 골라 내보낸다. 자리가 다시 열리고 되돌릴 수 없다 (C11, N4, N5)")
    @PostMapping("/{participantId}/remove")
    public RemovalResultResponse remove(
            @PathVariable Long participantId, @Valid @RequestBody ParticipantRemoveRequest request) {
        Long hostId = CurrentMember.id();
        // 글 번호는 트랜잭션을 열기 전에 얻는다. 안에서 얻으면 연결을 둘 쥔다 (ApplicationLookup 참고)
        Long meetupId = participantLookup.meetupIdOf(participantId);
        // 쓰기에는 트랜잭션을 걸지 않는다. 잠금 경합 때 새 트랜잭션이 필요하다
        return RemovalResultResponse.of(concurrencyRetry.call(
                "참가자 내보내기",
                () -> participationService.remove(hostId, meetupId, participantId, request.reason())));
    }
}
