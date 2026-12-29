package com.minton.match.common.domain;

/**
 * 급수. 본인이 신고한다(A3).
 *
 * <p>기준은 대회 이력이다. 자세한 내용과 설명 문구는 {@code docs/product/03-skill-levels.md}에 있다.
 *
 * <p>구간을 비교해야 하므로 순서를 숫자로 함께 둔다. 데이터베이스에는 이름으로 저장한다.
 */
public enum SkillLevel {
    BEGINNER(1, "초심"),
    D(2, "D"),
    C(3, "C"),
    B(4, "B"),
    A(5, "A"),
    S(6, "S");

    private final int order;
    private final String label;

    SkillLevel(int order, String label) {
        this.order = order;
        this.label = label;
    }

    public int order() {
        return order;
    }

    public String label() {
        return label;
    }

    public boolean isAtLeast(SkillLevel other) {
        return this.order >= other.order;
    }

    public boolean isAtMost(SkillLevel other) {
        return this.order <= other.order;
    }
}
