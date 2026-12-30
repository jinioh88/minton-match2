package com.minton.match.meetup.service;

import com.minton.match.common.domain.SkillLevel;
import com.minton.match.common.reference.Area;
import com.minton.match.meetup.domain.MeetupType;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * 모집 글 찾기 조건 (S04).
 *
 * @param from 한국 시간 기준 시작 날짜 (포함)
 * @param to 한국 시간 기준 끝 날짜 (포함)
 * @param skillLevels 이 급수가 드는 구간이 있는 글만. <b>자리가 찬 구간도 포함한다</b>(D34)
 * @param beginnerWelcome 초심 자리가 <b>남은</b> 글만 (D22)
 * @param onlyForMe 내 급수로 갈 수 있는 글만. 자리와 성별 조건까지 본다 (D34)
 */
public record MeetupSearchConditions(
        List<Area> areas,
        LocalDate from,
        LocalDate to,
        Set<SkillLevel> skillLevels,
        MeetupType type,
        boolean beginnerWelcome,
        boolean onlyForMe,
        MeetupViewer viewer) {}
