package com.minton.match.common.reference;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 고를 수 있는 동네. 서울 전역과 고양시 세 구만 둔다(B2).
 *
 * <p>코드는 행정표준코드의 시군구 코드 5자리다.
 *
 * <p>코드는 2026-12-29에 <a href="https://www.code.go.kr/stdcode/regCodeL.do">행정표준코드관리시스템</a>에서 28개를 하나씩
 * 대조해 확인했다. 코드와 이름이 모두 일치한다.
 */
public enum Area {
    JONGNO("11110", "종로구", Sido.SEOUL),
    JUNG("11140", "중구", Sido.SEOUL),
    YONGSAN("11170", "용산구", Sido.SEOUL),
    SEONGDONG("11200", "성동구", Sido.SEOUL),
    GWANGJIN("11215", "광진구", Sido.SEOUL),
    DONGDAEMUN("11230", "동대문구", Sido.SEOUL),
    JUNGNANG("11260", "중랑구", Sido.SEOUL),
    SEONGBUK("11290", "성북구", Sido.SEOUL),
    GANGBUK("11305", "강북구", Sido.SEOUL),
    DOBONG("11320", "도봉구", Sido.SEOUL),
    NOWON("11350", "노원구", Sido.SEOUL),
    EUNPYEONG("11380", "은평구", Sido.SEOUL),
    SEODAEMUN("11410", "서대문구", Sido.SEOUL),
    MAPO("11440", "마포구", Sido.SEOUL),
    YANGCHEON("11470", "양천구", Sido.SEOUL),
    GANGSEO("11500", "강서구", Sido.SEOUL),
    GURO("11530", "구로구", Sido.SEOUL),
    GEUMCHEON("11545", "금천구", Sido.SEOUL),
    YEONGDEUNGPO("11560", "영등포구", Sido.SEOUL),
    DONGJAK("11590", "동작구", Sido.SEOUL),
    GWANAK("11620", "관악구", Sido.SEOUL),
    SEOCHO("11650", "서초구", Sido.SEOUL),
    GANGNAM("11680", "강남구", Sido.SEOUL),
    SONGPA("11710", "송파구", Sido.SEOUL),
    GANGDONG("11740", "강동구", Sido.SEOUL),

    DEOKYANG("41281", "덕양구", Sido.GOYANG),
    ILSANDONG("41285", "일산동구", Sido.GOYANG),
    ILSANSEO("41287", "일산서구", Sido.GOYANG);

    /** 시도 묶음. 화면에서 구를 묶어 보여줄 때 쓴다. */
    public enum Sido {
        SEOUL("서울특별시"),
        GOYANG("경기도 고양시");

        private final String label;

        Sido(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private static final Map<String, Area> BY_CODE =
            Arrays.stream(values()).collect(Collectors.toUnmodifiableMap(Area::code, Function.identity()));

    private final String code;
    private final String name;
    private final Sido sido;

    Area(String code, String name, Sido sido) {
        this.code = code;
        this.name = name;
        this.sido = sido;
    }

    public String code() {
        return code;
    }

    public String areaName() {
        return name;
    }

    public Sido sido() {
        return sido;
    }

    public static Optional<Area> findByCode(String code) {
        return Optional.ofNullable(BY_CODE.get(code));
    }

    public static boolean exists(String code) {
        return BY_CODE.containsKey(code);
    }

    /** 시도 순서, 그 안에서는 코드 순서로 돌려준다. */
    public static List<Area> allOrdered() {
        return Arrays.stream(values()).toList();
    }
}
