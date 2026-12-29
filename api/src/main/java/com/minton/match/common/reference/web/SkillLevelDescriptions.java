package com.minton.match.common.reference.web;

import com.minton.match.common.domain.SkillLevel;
import java.util.EnumMap;
import java.util.Map;

/**
 * 급수별 설명 문구(A3).
 *
 * <p>문구는 {@code docs/product/03-skill-levels.md}에 있는 값을 그대로 옮긴 것이다. 문서가 바뀌면 여기도 바꾼다.
 */
final class SkillLevelDescriptions {

    static final String UNDEFINED = "(문구 미정)";

    private static final Map<SkillLevel, String> DESCRIPTIONS = new EnumMap<>(SkillLevel.class);

    static {
        DESCRIPTIONS.put(SkillLevel.BEGINNER, "시작한 지 2년이 안 됐고, 대회에 나간 적이 없어요");
        DESCRIPTIONS.put(SkillLevel.D, "시작한 지 2년이 넘었거나, 대회에 나간 적이 있어요");
        DESCRIPTIONS.put(SkillLevel.C, "D조 대회에서 우승한 적이 있어요");
        DESCRIPTIONS.put(SkillLevel.B, "C조 대회에서 우승한 적이 있어요");
        DESCRIPTIONS.put(SkillLevel.A, "B조 대회에서 우승한 적이 있어요");
        DESCRIPTIONS.put(SkillLevel.S, "선수로 활동한 적이 있어요");
    }

    private SkillLevelDescriptions() {}

    static String of(SkillLevel level) {
        return DESCRIPTIONS.getOrDefault(level, UNDEFINED);
    }
}
