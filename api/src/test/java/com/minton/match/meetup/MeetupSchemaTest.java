package com.minton.match.meetup;

import static org.assertj.core.api.Assertions.assertThat;

import com.minton.match.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * {@code ddl-auto}가 만든 테이블의 제약을 확인한다.
 *
 * <p>같은 컬럼을 관계와 읽기 전용 값으로 두 번 매핑하면 제약이 느슨한 쪽으로 만들어진다. 실제로 {@code host_id}가 한 번
 * {@code NULL} 허용으로 만들어진 적이 있어 테스트로 남긴다.
 */
@IntegrationTest
class MeetupSchemaTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    @DisplayName("주최자 번호는 비어 있을 수 없다")
    void hostIdIsNotNull() {
        assertThat(isNullable("meetup", "host_id")).isEqualTo("NO");
    }

    @Test
    @DisplayName("같은 글에 같은 급수의 확보 인원은 한 번만 들어간다")
    void reservedCountIsUnique() {
        Integer count = jdbcClient
                .sql("select count(*) from information_schema.table_constraints"
                        + " where table_name = 'reserved_count' and constraint_name = 'uk_reserved_count'"
                        + " and constraint_type = 'UNIQUE'")
                .query(Integer.class)
                .single();
        assertThat(count).isEqualTo(1);
    }

    private String isNullable(String table, String column) {
        return jdbcClient
                .sql("select is_nullable from information_schema.columns"
                        + " where table_name = :table and column_name = :column")
                .param("table", table)
                .param("column", column)
                .query(String.class)
                .single();
    }
}
