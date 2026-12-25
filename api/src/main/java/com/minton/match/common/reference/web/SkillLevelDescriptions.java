package com.minton.match.common.reference.web;

import com.minton.match.common.domain.SkillLevel;
import java.util.EnumMap;
import java.util.Map;

/**
 * 급수별 설명 문구(A3).
 *
 * <p><b>문구가 아직 정해지지 않았다.</b> {@code docs/product/}에 없어 공통 세션에 요청해 두었고, 정해지면 여기를 채운다.
 */
final class SkillLevelDescriptions {

    static final String UNDEFINED = "(문구 미정)";

    private static final Map<SkillLevel, String> DESCRIPTIONS = new EnumMap<>(SkillLevel.class);

    private SkillLevelDescriptions() {}

    static String of(SkillLevel level) {
        return DESCRIPTIONS.getOrDefault(level, UNDEFINED);
    }
}
