package com.minton.match.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 테스트끼리 같은 회원을 쓰지 않는지.
 *
 * <p><b>테스트를 여럿이 한 데이터베이스에서 돌린다.</b> 제공사 회원 번호나 닉네임이 겹치면 뒤에 오는 테스트가
 * 가입에 실패하는데, <b>깨지는 것은 번호를 겹치게 쓴 쪽이 아니라 엉뚱한 테스트다.</b> 2027-01-02에만 세 번
 * 겪었다 — `ProfileTest`와 `DeviceConcurrencyTest`가 남의 번호 때문에 깨졌다.
 *
 * <p>그래서 겹치는지를 여기서 먼저 잡는다. 실패하면 <b>어느 파일끼리 겹쳤는지</b> 알려 준다.
 *
 * <p>소스를 읽는 테스트라 보통과 다르지만, 같은 실수를 네 번 겪는 것보다 낫다. Gradle은 프로젝트 폴더에서
 * 테스트를 돌리므로 상대 경로로 찾는다.
 */
class TestFixtureUniquenessTest {

    private static final Path TEST_SOURCES = Path.of("src/test/java");

    private static final Pattern PROVIDER_USER_ID = Pattern.compile("\"kakao-(\\d+)\"");

    /**
     * 제공사 회원 번호 바로 뒤에 오는 닉네임.
     *
     * <p>{@code signUpActive(client, "kakao-1", "닉네임")}만 보지 않는다. 테스트마다 자기 도우미를 두기도 해서
     * (예: 선호 동네를 정해 가입하는 것), <b>번호 다음에 오는 문자</b>를 닉네임으로 본다.
     */
    private static final Pattern NICKNAME = Pattern.compile("\"kakao-\\d+\",\\s*\"([^\"]+)\"");

    @Test
    @DisplayName("제공사 회원 번호를 두 테스트가 함께 쓰지 않는다")
    void providerUserIdsAreUnique() {
        assertThat(duplicatesOf(PROVIDER_USER_ID))
                .describedAs("같은 번호를 쓰면 뒤에 오는 테스트의 가입이 실패한다. 겹친 것: %s", duplicatesOf(PROVIDER_USER_ID))
                .isEmpty();
    }

    @Test
    @DisplayName("닉네임을 두 테스트가 함께 쓰지 않는다")
    void nicknamesAreUnique() {
        assertThat(duplicatesOf(NICKNAME))
                .describedAs("닉네임은 중복될 수 없다. 겹친 것: %s", duplicatesOf(NICKNAME))
                .isEmpty();
    }

    /** 값마다 그 값을 쓰는 파일을 모으고, 둘 이상인 것만 돌려준다. */
    private Map<String, Set<String>> duplicatesOf(Pattern pattern) {
        Map<String, Set<String>> byValue = new LinkedHashMap<>();
        for (Path file : javaFiles()) {
            Matcher matcher = pattern.matcher(read(file));
            while (matcher.find()) {
                byValue.computeIfAbsent(matcher.group(1), key -> new LinkedHashSet<>())
                        .add(file.getFileName().toString());
            }
        }
        Map<String, Set<String>> duplicates = new LinkedHashMap<>();
        byValue.forEach((value, files) -> {
            if (files.size() > 1) {
                duplicates.put(value, files);
            }
        });
        return duplicates;
    }

    private java.util.List<Path> javaFiles() {
        try (Stream<Path> paths = Files.walk(TEST_SOURCES)) {
            return paths.filter(path -> path.toString().endsWith(".java")).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
