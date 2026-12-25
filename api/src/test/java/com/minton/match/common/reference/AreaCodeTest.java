package com.minton.match.common.reference;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 동네 코드가 겹치지 않고 형식이 맞는지 본다. */
class AreaCodeTest {

    @Test
    @DisplayName("코드는 다섯 자리 숫자이고 겹치지 않는다")
    void codesAreUniqueFiveDigits() {
        assertThat(Area.values()).hasSize(28);
        assertThat(Arrays.stream(Area.values()).map(Area::code).collect(Collectors.toSet()))
                .hasSize(28);
        assertThat(Area.values()).allSatisfy(area -> assertThat(area.code()).matches("[0-9]{5}"));
    }

    @Test
    @DisplayName("없는 코드는 찾히지 않는다")
    void unknownCode() {
        assertThat(Area.findByCode("99999")).isEmpty();
        assertThat(Area.exists("11680")).isTrue();
    }
}
