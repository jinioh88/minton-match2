package com.minton.match;

import com.minton.match.support.TestcontainersConfiguration;
import org.springframework.boot.SpringApplication;

/** Testcontainers로 띄운 PostgreSQL에 붙여 애플리케이션을 실행한다. 로컬에서 Compose 없이 띄울 때 쓴다. */
public class TestMatchApiApplication {

    public static void main(String[] args) {
        SpringApplication.from(MatchApiApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
}
