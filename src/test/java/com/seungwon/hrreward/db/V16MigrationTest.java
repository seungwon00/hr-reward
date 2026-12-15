package com.seungwon.hrreward.db;

import com.seungwon.hrreward.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// V16 (조직 종류): 기본 STORE, 허용 값만
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V16MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void typeDefaultsToStore() {
        jdbcTemplate.update("INSERT INTO stores (name, status, created_at, updated_at) VALUES ('매장', 'ACTIVE', NOW(6), NOW(6))");
        Long id = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        assertThat(jdbcTemplate.queryForObject("SELECT type FROM stores WHERE id = ?", String.class, id))
                .isEqualTo("STORE");
    }

    @Test
    void onlyKnownTypesAreAllowed() {
        jdbcTemplate.update("""
                INSERT INTO stores (name, type, status, created_at, updated_at)
                VALUES ('학원', 'ACADEMY', 'ACTIVE', NOW(6), NOW(6))
                """);

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO stores (name, type, status, created_at, updated_at)
                VALUES ('학교', 'SCHOOL', 'ACTIVE', NOW(6), NOW(6))
                """)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO stores (name, type, status, created_at, updated_at)
                VALUES ('없음', NULL, 'ACTIVE', NOW(6), NOW(6))
                """)).isInstanceOf(DataAccessException.class);
    }
}
