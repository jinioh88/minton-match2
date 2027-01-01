package com.minton.match.meetup.web.dto;

import com.minton.match.meetup.service.MeetupViewer;
import com.minton.match.meetup.service.MyMeetupService;
import java.util.List;

/** 내 모임 한 쪽 (S12). */
public record MyMeetupPageResponse(List<MyMeetupResponse> items, String nextCursor) {

    public static MyMeetupPageResponse of(MyMeetupService.Page page, MeetupViewer viewer) {
        return new MyMeetupPageResponse(
                page.items().stream().map(item -> MyMeetupResponse.of(item, viewer)).toList(),
                page.nextCursor());
    }
}
