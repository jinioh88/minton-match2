package com.minton.match.meetup.domain;

/** 경기 종류 (B1, D25). 여러 개를 고를 수 있다. */
public enum MatchType {
    MENS_DOUBLES("남복"),
    WOMENS_DOUBLES("여복"),
    MIXED_DOUBLES("혼복"),
    SINGLES("단식");

    private final String label;

    MatchType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
