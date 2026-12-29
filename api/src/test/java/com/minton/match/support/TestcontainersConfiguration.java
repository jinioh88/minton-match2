package com.minton.match.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 테스트용 MySQL. 운영 RDS와 같은 주 버전을 쓴다.
 *
 * <p>H2는 쓰지 않는다. 정원 초과 방지가 행 잠금에 기대고 있어 잠금 동작이 다른 H2로는 결과를 믿을 수 없다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    /** compose.yaml, 운영 RDS와 같은 주 버전이어야 한다. */
    public static final String MYSQL_IMAGE = "mysql:8.4.8";

    @Bean
    @ServiceConnection
    MySQLContainer mysqlContainer() {
        return new MySQLContainer(DockerImageName.parse(MYSQL_IMAGE));
    }
}
