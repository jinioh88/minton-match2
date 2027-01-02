package com.minton.match.meetup.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 글을 고치다 그사이 다른 기기가 먼저 고쳤을 때의 {@code 409} 응답 (web R9 ⑥).
 *
 * <p>공통 오류 형식에 {@code meetup}만 더한 것이다. 화면은 고치던 내용을 버리고 이 상세로 다시 채운다. 번호만 돌려주면 화면이 한 번 더
 * 조회해야 하고, 그사이 또 바뀔 수 있다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MeetupVersionConflictResponse(String code, String message, MeetupDetailResponse meetup) {}
