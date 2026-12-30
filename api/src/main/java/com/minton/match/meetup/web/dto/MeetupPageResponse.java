package com.minton.match.meetup.web.dto;

import com.minton.match.meetup.service.MeetupService;
import com.minton.match.meetup.service.MeetupViewer;
import java.util.List;

/**
 * 나눠 불러온 목록 한 쪽 (D23).
 *
 * @param nextCursor 다음 요청에 그대로 넣는다. {@code null}이면 끝이다
 */
public record MeetupPageResponse(List<MeetupCardResponse> items, String nextCursor) {

    public static MeetupPageResponse of(MeetupService.MeetupPage page, MeetupViewer viewer) {
        return new MeetupPageResponse(
                page.items().stream()
                        .map(meetup -> MeetupCardResponse.of(meetup, viewer))
                        .toList(),
                page.nextCursor());
    }
}
