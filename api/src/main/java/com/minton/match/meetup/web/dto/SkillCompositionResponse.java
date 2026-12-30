package com.minton.match.meetup.web.dto;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.meetup.domain.Meetup;
import java.util.List;
import java.util.Map;

/** 급수별 인원수 (B9). 주최자와 확보한 인원을 합친 수다(D29). */
public record SkillCompositionResponse(SkillLevel skillLevel, int count) {

    public static List<SkillCompositionResponse> of(Meetup meetup) {
        return meetup.composition().entrySet().stream()
                .map(SkillCompositionResponse::from)
                .toList();
    }

    private static SkillCompositionResponse from(Map.Entry<SkillLevel, Integer> entry) {
        return new SkillCompositionResponse(entry.getKey(), entry.getValue());
    }
}
