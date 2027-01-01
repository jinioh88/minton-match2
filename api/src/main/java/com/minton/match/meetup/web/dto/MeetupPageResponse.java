package com.minton.match.meetup.web.dto;

import com.minton.match.meetup.service.MeetupView;
import com.minton.match.meetup.service.MeetupViewer;
import java.util.List;

/**
 * 나눠 불러온 목록 한 쪽 (D23).
 *
 * @param nextCursor 다음 요청에 그대로 넣는다. {@code null}이면 끝이다
 */
public record MeetupPageResponse(List<MeetupCardResponse> items, String nextCursor) {

    public static MeetupPageResponse of(List<MeetupView> views, String nextCursor, MeetupViewer viewer) {
        return new MeetupPageResponse(
                views.stream().map(view -> MeetupCardResponse.of(view, viewer)).toList(), nextCursor);
    }
}
