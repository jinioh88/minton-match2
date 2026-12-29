package com.minton.match.member.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 선택 정보(구력, 레슨 기간, 소개)를 적는 데 대한 동의(L10).
 *
 * @param version 동의 화면에 보여준 안내문의 시행일 (`YYYY-MM-DD`)
 */
public record OptionalInfoConsentRequest(
        @NotBlank(message = "동의한 안내문을 알 수 없어요") @Size(max = 20, message = "동의 정보가 올바르지 않아요")
                String version) {}
