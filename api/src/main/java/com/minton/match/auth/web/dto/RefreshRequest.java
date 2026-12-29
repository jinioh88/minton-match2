package com.minton.match.auth.web.dto;

import jakarta.validation.constraints.NotBlank;

public record RefreshRequest(@NotBlank(message = "다시 로그인해 주세요") String refreshToken) {}
