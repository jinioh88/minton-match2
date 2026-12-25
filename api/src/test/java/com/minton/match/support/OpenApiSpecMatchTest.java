package com.minton.match.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.yaml.snakeyaml.Yaml;
import tools.jackson.databind.ObjectMapper;

/**
 * 손으로 쓴 명세와 실제 구현이 어긋나지 않는지 본다 (D5, T21).
 *
 * <p>앱과 웹은 {@code shared/api-spec/openapi.yaml}을 보고 개발하므로, 구현에만 있거나 명세에만 있는 주소가 생기면 여기서 깨진다.
 *
 * <p>비교하는 것은 주소와 메서드까지다. 필드 하나하나까지 맞추면 명세를 고칠 때마다 테스트가 깨져 오히려 방해가 된다.
 */
@IntegrationTest
class OpenApiSpecMatchTest {

    /** Gradle은 프로젝트 폴더(api/)에서 테스트를 돌린다. */
    private static final Path SPEC = Path.of("..", "shared", "api-spec", "openapi.yaml");

    @Autowired
    private RestTestClient client;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("명세에 적은 주소와 구현한 주소가 같다")
    void pathsMatch() throws Exception {
        Set<String> written = readWrittenSpec();
        Set<String> implemented = readImplementedSpec();

        assertThat(implemented)
                .describedAs("명세에 없는데 구현된 주소가 있다. 명세를 고치고 CHANGELOG에 남겨야 한다")
                .containsAll(written);
        assertThat(written)
                .describedAs("명세에 있는데 구현되지 않은 주소가 있다")
                .containsAll(implemented);
    }

    private Set<String> readWrittenSpec() throws Exception {
        assertThat(SPEC).describedAs("명세 파일을 찾을 수 없다: %s", SPEC.toAbsolutePath()).exists();
        try (InputStream in = Files.newInputStream(SPEC)) {
            Map<String, Object> spec = new Yaml().load(in);
            return operations(spec);
        }
    }

    private Set<String> readImplementedSpec() {
        String body = client.get()
                .uri("/v3/api-docs")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult()
                .getResponseBody();
        return operations(objectMapper.readValue(body, Map.class));
    }

    /** `GET /api/v1/areas` 같은 문자열 묶음으로 바꾼다. Swagger 자체 주소는 뺀다. */
    @SuppressWarnings("unchecked")
    private Set<String> operations(Map<String, Object> spec) {
        List<String> methods = List.of("get", "post", "put", "patch", "delete");
        Set<String> result = new TreeSet<>();
        Map<String, Map<String, Object>> paths = (Map<String, Map<String, Object>>) spec.get("paths");
        paths.forEach((path, operations) -> {
            if (!path.startsWith("/api/")) {
                return;
            }
            operations.keySet().stream()
                    .filter(methods::contains)
                    .forEach(method -> result.add(method.toUpperCase() + " " + path));
        });
        return result;
    }
}
