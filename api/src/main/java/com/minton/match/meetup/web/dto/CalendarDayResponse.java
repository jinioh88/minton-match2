package com.minton.match.meetup.web.dto;

import com.minton.match.meetup.repository.MeetupSearchRepository;
import java.time.LocalDate;
import java.util.List;

/** 모임이 있는 날과 그날의 글 수. 날짜는 한국 시간 기준이다(D28). */
public record CalendarDayResponse(LocalDate date, int count) {

    public static List<CalendarDayResponse> of(List<MeetupSearchRepository.DateCount> counts) {
        return counts.stream()
                .map(each -> new CalendarDayResponse(each.date(), each.count()))
                .toList();
    }
}
