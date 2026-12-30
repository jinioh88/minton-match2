package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 모집 글을 올리다 난 {@code 409} 응답.
 *
 * <p>공통 오류 형식에 {@code meetupId}만 더한 것이다(D35). 같은 글을 또 올렸을 때 앱이 그 글의 상세로 보낼 수 있어야 한다.
 * 모든 오류가 쓰는 형식에 칸을 더하면 쓰지 않는 응답에도 빈 칸이 생기므로 이 응답만 따로 둔다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MeetupConflictResponse(String code, String message, Long meetupId) {}
