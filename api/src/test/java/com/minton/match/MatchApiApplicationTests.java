package com.minton.match;

import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class MatchApiApplicationTests {

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    @DisplayName("애플리케이션이 뜨고 MySQL 8.4에 붙는다")
    void connectsToMysql() {
        String version = jdbcClient.sql("select version()").query(String.class).single();

        assertThat(version).startsWith("8.4");
    }
}
