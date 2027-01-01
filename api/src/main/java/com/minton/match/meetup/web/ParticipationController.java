package com.minton.match.meetup.web;

import com.minton.match.common.support.ConcurrencyRetry;
import com.minton.match.common.web.CurrentMember;
import com.minton.match.meetup.service.MeetupView;
import com.minton.match.meetup.service.MeetupViewFactory;
import com.minton.match.meetup.service.ParticipationService;
import com.minton.match.meetup.web.dto.CancellationResultResponse;
import com.minton.match.meetup.web.dto.ParticipantResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 참가와 참가 취소 (S10). */
@Tag(name = "participation", description = "참가와 참가 취소 (S10)")
@Validated
@RestController
@RequestMapping("/api/v1/meetups/{meetupId}/participants")
public class ParticipationController {

    private final ParticipationService participationService;
    private final MeetupViewFactory viewFactory;
    private final ConcurrencyRetry concurrencyRetry;

    public ParticipationController(
            ParticipationService participationService,
            MeetupViewFactory viewFactory,
            ConcurrencyRetry concurrencyRetry) {
        this.participationService = participationService;
        this.viewFactory = viewFactory;
        this.concurrencyRetry = concurrencyRetry;
    }

    @Operation(summary = "참가자 보기 (주최자)", description = "이번 범위에서는 주최자만 볼 수 있다 (D46)")
    @Transactional(readOnly = true)
    @GetMapping
    public List<ParticipantResponse> participants(
            @PathVariable Long meetupId, @RequestParam(required = false) Boolean includeCanceled) {
        MeetupView view = viewFactory.byId(meetupId);
        return participationService
                .findParticipants(CurrentMember.id(), meetupId, Boolean.TRUE.equals(includeCanceled))
                .stream()
                .map(participant -> ParticipantResponse.of(participant, view))
                .toList();
    }

    @Operation(
            summary = "참가 취소 (승인 뒤)",
            description = "자리가 다시 열린다. 시작 시각부터는 취소할 수 없다 (S10, D50)")
    @DeleteMapping("/me")
    public CancellationResultResponse cancel(@PathVariable Long meetupId) {
        Long memberId = CurrentMember.id();
        // 쓰기에는 트랜잭션을 걸지 않는다. 잠금 경합 때 새 트랜잭션이 필요하다
        return CancellationResultResponse.of(
                concurrencyRetry.call("참가 취소", () -> participationService.cancel(memberId, meetupId)));
    }
}
