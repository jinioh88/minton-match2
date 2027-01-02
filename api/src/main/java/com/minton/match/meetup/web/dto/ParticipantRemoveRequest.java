package com.minton.match.meetup.web.dto;

import com.minton.match.meetup.domain.RemovalReason;
import jakarta.validation.constraints.NotNull;

/** 참가자를 내보낼 때의 요청 (C11, N4). 이유는 반드시 고른다. */
public record ParticipantRemoveRequest(@NotNull(message = "이유를 골라 주세요") RemovalReason reason) {}
