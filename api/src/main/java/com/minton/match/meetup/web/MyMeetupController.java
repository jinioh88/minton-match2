package com.minton.match.meetup.web;

import com.minton.match.common.web.CurrentMember;
import com.minton.match.meetup.service.MeetupPolicy;
import com.minton.match.meetup.service.MeetupViewer;
import com.minton.match.meetup.service.MyMeetupRole;
import com.minton.match.meetup.service.MyMeetupService;
import com.minton.match.meetup.service.MyMeetupWhen;
import com.minton.match.meetup.web.dto.MyMeetupPageResponse;
import com.minton.match.member.domain.Member;
import com.minton.match.member.service.MemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 내 모임 (S12). */
@Tag(name = "member", description = "내 모임 (S12)")
@Validated
@RestController
@RequestMapping("/api/v1/members/me/meetups")
public class MyMeetupController {

    private final MyMeetupService myMeetupService;
    private final MemberService memberService;

    public MyMeetupController(MyMeetupService myMeetupService, MemberService memberService) {
        this.myMeetupService = myMeetupService;
        this.memberService = memberService;
    }

    @Operation(summary = "내 모임", description = "내가 올리거나 신청하거나 참가한 모임 (S12, A10)")
    @Transactional(readOnly = true)
    @GetMapping
    public MyMeetupPageResponse myMeetups(
            @RequestParam(required = false) List<MyMeetupRole> role,
            @RequestParam(required = false) MyMeetupWhen when,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) @Min(1) @Max(MeetupPolicy.MAX_PAGE_SIZE) Integer size) {
        Long memberId = CurrentMember.id();
        Member member = memberService.get(memberId);
        Set<MyMeetupRole> roles = role == null || role.isEmpty() ? Set.of() : EnumSet.copyOf(role);

        return MyMeetupPageResponse.of(
                myMeetupService.find(
                        memberId, roles, when == null ? MyMeetupWhen.UPCOMING : when, cursor, size),
                MeetupViewer.of(member));
    }
}
