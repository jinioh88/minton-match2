package com.minton.match.member.service;

import com.minton.match.common.domain.Gender;
import com.minton.match.common.domain.SkillLevel;
import java.util.List;

/**
 * 프로필 입력 (가입 마무리).
 *
 * @param nickname 닉네임
 * @param gender 성별
 * @param skillLevel 급수
 * @param areaCodes 선호 동네 1~3곳
 * @param careerMonths 구력(개월). 선택
 * @param lessonMonths 레슨 기간(개월). 선택
 * @param introduction 소개. 선택
 * @param optionalInfoConsentVersion 선택 정보에 동의한 안내문의 시행일. 선택 정보를 적지 않으면 {@code null}
 */
public record ProfileCommand(
        String nickname,
        Gender gender,
        SkillLevel skillLevel,
        List<String> areaCodes,
        Integer careerMonths,
        Integer lessonMonths,
        String introduction,
        String optionalInfoConsentVersion) {}
