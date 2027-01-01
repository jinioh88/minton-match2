package com.minton.match.meetup.web;

import com.minton.match.common.support.ConcurrencyRetry;
import com.minton.match.common.web.CurrentMember;
import com.minton.match.meetup.domain.Application;
import com.minton.match.meetup.domain.ApplicationStatus;
import com.minton.match.meetup.service.ApplicationLookup;
import com.minton.match.meetup.service.ApplicationService;
import com.minton.match.meetup.service.MeetupView;
import com.minton.match.meetup.service.MeetupViewFactory;
import com.minton.match.meetup.service.MemberStatsService;
import com.minton.match.meetup.web.dto.ApplicantResponse;
import com.minton.match.meetup.web.dto.ApplicationCreateRequest;
import com.minton.match.meetup.web.dto.MyApplicationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 신청과 승인 (S07, S08).
 *
 * <p>쓰기는 모두 모집 글 행을 잠그므로 잠금 경합이 날 수 있다. <b>트랜잭션 바깥에서 다시 해야</b> 하므로 쓰기 메서드에는 트랜잭션을 걸지 않고
 * {@link ConcurrencyRetry}를 거친다.
 */
@Tag(name = "application", description = "신청과 승인 (S07, S08)")
@Validated
@RestController
@RequestMapping("/api/v1")
public class ApplicationController {

    private final ApplicationService applicationService;
    private final ApplicationLookup applicationLookup;
    private final MemberStatsService memberStatsService;
    private final MeetupViewFactory viewFactory;
    private final ConcurrencyRetry concurrencyRetry;

    public ApplicationController(
            ApplicationService applicationService,
            ApplicationLookup applicationLookup,
            MemberStatsService memberStatsService,
            MeetupViewFactory viewFactory,
            ConcurrencyRetry concurrencyRetry) {
        this.applicationService = applicationService;
        this.applicationLookup = applicationLookup;
        this.memberStatsService = memberStatsService;
        this.viewFactory = viewFactory;
        this.concurrencyRetry = concurrencyRetry;
    }

    @Operation(summary = "신청하기", description = "한마디를 적어 신청한다 (S07). 구간은 서버가 내 급수로 정한다")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/meetups/{meetupId}/applications")
    public MyApplicationResponse apply(
            @PathVariable Long meetupId, @Valid @RequestBody(required = false) ApplicationCreateRequest request) {
        Long memberId = CurrentMember.id();
        String message = request == null ? null : request.message();
        Application application =
                concurrencyRetry.call("신청하기", () -> applicationService.apply(memberId, meetupId, message));
        return MyApplicationResponse.of(application, viewFactory.byId(meetupId));
    }

    @Operation(summary = "신청 취소 (승인 전)", description = "승인 전에는 자유롭게 취소한다 (S07)")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/meetups/{meetupId}/applications/me")
    public void cancelApplication(@PathVariable Long meetupId) {
        Long memberId = CurrentMember.id();
        concurrencyRetry.call("신청 취소", () -> {
            applicationService.cancelApplication(memberId, meetupId);
            return null;
        });
    }

    @Operation(summary = "신청자 보기 (주최자)", description = "승인을 판단할 값을 한 번에 돌려준다 (S08)")
    @Transactional(readOnly = true)
    @GetMapping("/meetups/{meetupId}/applications")
    public List<ApplicantResponse> applicants(
            @PathVariable Long meetupId, @RequestParam(required = false) List<ApplicationStatus> status) {
        Long hostId = CurrentMember.id();
        MeetupView view = viewFactory.byId(meetupId);
        return applicationService.findApplicants(hostId, meetupId, status).stream()
                .map(application -> ApplicantResponse.of(
                        application, memberStatsService.of(application.member(), hostId), view))
                .toList();
    }

    @Operation(summary = "승인하기", description = "구간 정원을 넘지 않도록 글 행을 잠근 뒤 인원을 센다 (S08)")
    @PostMapping("/applications/{applicationId}/approve")
    public ApplicantResponse approve(@PathVariable Long applicationId) {
        Long hostId = CurrentMember.id();
        // 쓰기에는 트랜잭션을 걸지 않는다. 잠금 경합으로 다시 할 때 트랜잭션이 새로 시작해야 하고,
        // 읽기 전용 트랜잭션 안에서는 바뀐 내용이 저장되지 않는다.
        //
        // 잠글 글의 번호를 여기서 먼저 얻는다. 승인 트랜잭션 안에서 읽으면 그 읽기가 스냅숏을 정하고,
        // 트랜잭션 안에서 다른 트랜잭션으로 읽으면 연결을 둘 쥐어 풀이 마른다.
        Long meetupId = applicationLookup.meetupIdOf(applicationId);
        Application application =
                concurrencyRetry.call("승인하기", () -> applicationService.approve(hostId, applicationId, meetupId));
        return ApplicantResponse.of(
                application,
                memberStatsService.of(application.member(), hostId),
                viewFactory.byId(meetupId));
    }

    @Operation(summary = "거절하기", description = "사유는 받지 않는다 (S08)")
    @PostMapping("/applications/{applicationId}/reject")
    public ApplicantResponse reject(@PathVariable Long applicationId) {
        Long hostId = CurrentMember.id();
        Long meetupId = applicationLookup.meetupIdOf(applicationId);
        Application application =
                concurrencyRetry.call("거절하기", () -> applicationService.reject(hostId, applicationId, meetupId));
        return ApplicantResponse.of(
                application,
                memberStatsService.of(application.member(), hostId),
                viewFactory.byId(meetupId));
    }
}
