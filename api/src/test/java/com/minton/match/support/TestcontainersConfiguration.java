package com.minton.match.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 테스트용 PostgreSQL. 운영과 같은 주 버전을 쓴다.
 *
 * <p>H2는 쓰지 않는다. 정원 초과 방지가 행 잠금에 기대고 있어 잠금 동작이 다른 H2로는 결과를 믿을 수 없다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    /** compose.yaml과 같은 주 버전이어야 한다. */
    public static final String POSTGRES_IMAGE = "postgres:18";

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer(DockerImageName.parse(POSTGRES_IMAGE));
    }
}
