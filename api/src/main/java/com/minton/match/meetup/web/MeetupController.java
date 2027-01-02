package com.minton.match.meetup.web;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.common.error.BusinessException;
import com.minton.match.common.error.CommonErrorCode;
import com.minton.match.common.reference.Area;
import com.minton.match.common.support.ConcurrencyRetry;
import com.minton.match.common.web.CurrentMember;
import com.minton.match.meetup.domain.Meetup;
import com.minton.match.meetup.domain.MeetupType;
import com.minton.match.meetup.error.MeetupErrorCode;
import com.minton.match.meetup.error.MeetupVersionMismatchException;
import com.minton.match.meetup.service.MeetupPolicy;
import com.minton.match.meetup.service.MeetupSearchConditions;
import com.minton.match.meetup.service.MeetupDetailAssembler;
import com.minton.match.meetup.service.MeetupViewFactory;
import com.minton.match.meetup.service.MeetupService;
import com.minton.match.meetup.service.MeetupViewer;
import com.minton.match.meetup.web.dto.CalendarDayResponse;
import com.minton.match.meetup.web.dto.MeetupCancellationResponse;
import com.minton.match.meetup.web.dto.MeetupCreateRequest;
import com.minton.match.meetup.web.dto.MeetupDetailResponse;
import com.minton.match.meetup.web.dto.MeetupPageResponse;
import com.minton.match.meetup.web.dto.MeetupUpdateRequest;
import com.minton.match.member.domain.Member;
import com.minton.match.member.service.MemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 모집 글 (S03~S06).
 *
 * <p>조회 세 곳은 선택 인증이다. 토큰이 없으면 비회원으로 보고, 토큰이 틀렸으면 Spring Security가 먼저 401을 내보낸다. 만료된 토큰을 가진 사람이
 * 조용히 비회원으로 처리되면 주최자가 사라지고 순서가 뒤바뀐 화면을 보게 된다.
 */
@Tag(name = "meetup", description = "모집 글 (S03~S06)")
@Validated
@RestController
@RequestMapping("/api/v1/meetups")
public class MeetupController {

    private final MeetupService meetupService;
    private final MemberService memberService;
    private final MeetupViewFactory viewFactory;
    private final MeetupDetailAssembler detailAssembler;
    private final ConcurrencyRetry concurrencyRetry;

    public MeetupController(
            MeetupService meetupService,
            MemberService memberService,
            MeetupViewFactory viewFactory,
            MeetupDetailAssembler detailAssembler,
            ConcurrencyRetry concurrencyRetry) {
        this.meetupService = meetupService;
        this.memberService = memberService;
        this.viewFactory = viewFactory;
        this.detailAssembler = detailAssembler;
        this.concurrencyRetry = concurrencyRetry;
    }

    @Operation(summary = "모집 글 올리기", description = "급수 구간별 인원을 정해 모집 글을 올린다 (S03)")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public MeetupDetailResponse create(@Valid @RequestBody MeetupCreateRequest request) {
        // 여기에는 트랜잭션을 걸지 않는다. 잠금 경합으로 다시 할 때 트랜잭션이 새로 시작해야 한다.
        Long memberId = CurrentMember.id();
        // 잠금 경합이 나면 다시 해야 하므로 트랜잭션 바깥에서 부른다.
        Meetup meetup = concurrencyRetry.call("모집 글 올리기", () -> meetupService.create(memberId, request.toCommand()));
        return detailAssembler.assemble(meetup.id(), viewer(memberId), false);
    }

    @Operation(summary = "모집 글 찾기", description = "지역, 날짜, 급수, 유형으로 찾는다 (S04). 가입하지 않아도 볼 수 있다")
    @Transactional(readOnly = true)
    @GetMapping
    public MeetupPageResponse find(
            @RequestParam(required = false) List<String> areaCodes,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) List<SkillLevel> skillLevels,
            @RequestParam(required = false) MeetupType type,
            @RequestParam(required = false) Boolean beginnerWelcome,
            @RequestParam(required = false) Boolean onlyForMe,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) @Min(1) @Max(MeetupPolicy.MAX_PAGE_SIZE) Integer size) {
        MeetupViewer viewer = viewer(CurrentMember.idOrNull());
        MeetupSearchConditions conditions = conditions(
                areaCodes, dateFrom, dateTo, skillLevels, type, beginnerWelcome, onlyForMe, viewer);
        MeetupService.MeetupPage page = meetupService.find(conditions, cursor, size);
        return MeetupPageResponse.of(viewFactory.create(page.items()), page.nextCursor(), viewer);
    }

    @Operation(summary = "모임이 있는 날", description = "달력에 점을 찍을 날짜와 글 수 (S04)")
    @Transactional(readOnly = true)
    @GetMapping("/calendar")
    public List<CalendarDayResponse> calendar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) List<String> areaCodes,
            @RequestParam(required = false) List<SkillLevel> skillLevels,
            @RequestParam(required = false) MeetupType type,
            @RequestParam(required = false) Boolean beginnerWelcome,
            @RequestParam(required = false) Boolean onlyForMe) {
        MeetupViewer viewer = viewer(CurrentMember.idOrNull());
        MeetupSearchConditions conditions =
                conditions(areaCodes, from, to, skillLevels, type, beginnerWelcome, onlyForMe, viewer);
        return CalendarDayResponse.of(meetupService.calendar(conditions));
    }

    @Operation(summary = "모집 글 상세", description = "모집 글과 현재 급수 구성 (S05). 공유 페이지도 같은 주소를 쓴다 (S06)")
    @GetMapping("/{meetupId}")
    public MeetupDetailResponse detail(@PathVariable Long meetupId) {
        MeetupViewer viewer = viewer(CurrentMember.idOrNull());
        // 상세 조립이 읽기 트랜잭션을 들고 있다
        return detailAssembler.assemble(meetupId, viewer, CurrentMember.isProfileRequired());
    }

    @Operation(
            summary = "모집 글 수정하기 (주최자)",
            description = "보낸 항목만 바꾼다. 시작 전까지만 고칠 수 있고 마감한 글도 고칠 수 있다 (S11)")
    @PatchMapping("/{meetupId}")
    public MeetupDetailResponse update(
            @PathVariable Long meetupId, @Valid @RequestBody MeetupUpdateRequest request) {
        if (request.isEmpty()) {
            throw new BusinessException(CommonErrorCode.INVALID_REQUEST, "바꿀 항목이 없음");
        }
        // 여기에는 트랜잭션을 걸지 않는다. 잠금 경합으로 다시 할 때 트랜잭션이 새로 시작해야 한다.
        Long hostId = CurrentMember.id();
        try {
            concurrencyRetry.call("모집 글 수정", () -> meetupService.update(hostId, meetupId, request.toCommand()));
        } catch (MeetupVersionMismatchException e) {
            // 쓰기 트랜잭션이 되돌려진 뒤라, 지금 상세를 여기서 만들어 응답에 실어 보낸다 (web R9 ⑥)
            throw new MeetupVersionConflictException(detailAssembler.assemble(meetupId, viewer(hostId), false));
        }
        return detailAssembler.assemble(meetupId, viewer(hostId), false);
    }

    @Operation(summary = "마감하기 (주최자)", description = "더 이상 신청을 받지 않는다. 되돌릴 수 없다 (S11)")
    @PostMapping("/{meetupId}/close")
    public MeetupDetailResponse close(@PathVariable Long meetupId) {
        Long hostId = CurrentMember.id();
        concurrencyRetry.call("마감하기", () -> meetupService.close(hostId, meetupId));
        return detailAssembler.assemble(meetupId, viewer(hostId), false);
    }

    @Operation(summary = "취소하기 (주최자)", description = "기다리는 신청과 참가를 함께 정리한다. 되돌릴 수 없다 (S11)")
    @PostMapping("/{meetupId}/cancel")
    public MeetupCancellationResponse cancel(@PathVariable Long meetupId) {
        Long hostId = CurrentMember.id();
        return MeetupCancellationResponse.of(
                concurrencyRetry.call("모집 글 취소", () -> meetupService.cancel(hostId, meetupId)));
    }

    /** 토큰이 없으면 비회원, 있으면 급수와 성별까지 갖춘 회원. */
    private MeetupViewer viewer(Long memberId) {
        if (memberId == null) {
            return MeetupViewer.anonymous();
        }
        Member member = memberService.get(memberId);
        return MeetupViewer.of(member);
    }

    private MeetupSearchConditions conditions(
            List<String> areaCodes,
            LocalDate from,
            LocalDate to,
            List<SkillLevel> skillLevels,
            MeetupType type,
            Boolean beginnerWelcome,
            Boolean onlyForMe,
            MeetupViewer viewer) {
        boolean wantsOnlyForMe = Boolean.TRUE.equals(onlyForMe);
        if (wantsOnlyForMe && !viewer.hasSkillLevel()) {
            throw new BusinessException(MeetupErrorCode.LOGIN_REQUIRED_FILTER, "급수가 없는 사람의 내 급수만 요청");
        }
        LocalDate resolvedFrom = meetupService.defaultFrom(from);
        LocalDate resolvedTo = meetupService.defaultTo(to);
        if (resolvedTo.isBefore(resolvedFrom)) {
            throw new BusinessException(CommonErrorCode.INVALID_REQUEST, "끝 날짜가 시작 날짜보다 이름");
        }
        return new MeetupSearchConditions(
                toAreas(areaCodes),
                resolvedFrom,
                resolvedTo,
                toSkillLevels(skillLevels),
                type,
                Boolean.TRUE.equals(beginnerWelcome),
                wantsOnlyForMe,
                viewer);
    }

    private List<Area> toAreas(List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return List.of();
        }
        List<Area> areas = new ArrayList<>(codes.size());
        for (String code : codes) {
            areas.add(Area.findByCode(code)
                    .orElseThrow(() -> new BusinessException(CommonErrorCode.AREA_NOT_FOUND, code)));
        }
        return areas;
    }

    private Set<SkillLevel> toSkillLevels(List<SkillLevel> levels) {
        return levels == null || levels.isEmpty() ? Set.of() : EnumSet.copyOf(levels);
    }
}
