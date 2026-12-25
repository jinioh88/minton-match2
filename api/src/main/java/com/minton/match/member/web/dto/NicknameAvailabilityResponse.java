package com.minton.match.member.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minton.match.member.service.MemberService.NicknameAvailability;

/**
 * @param available 쓸 수 있는지
 * @param reason 쓸 수 없을 때만 들어간다
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NicknameAvailabilityResponse(boolean available, NicknameAvailability reason) {

    public static NicknameAvailabilityResponse from(NicknameAvailability availability) {
        return availability == NicknameAvailability.AVAILABLE
                ? new NicknameAvailabilityResponse(true, null)
                : new NicknameAvailabilityResponse(false, availability);
    }
}
