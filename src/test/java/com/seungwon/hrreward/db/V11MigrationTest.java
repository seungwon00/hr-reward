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

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V11MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void sessionGenerationDefaultsToZeroAndIsRequired() {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v11@test.com', '직원', '01000000000', 'ACTIVE', NOW(6), NOW(6))
                """);
        Long id = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        assertThat(jdbcTemplate.queryForObject("SELECT session_generation FROM users WHERE id = ?", Long.class, id))
                .isZero();
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE users SET session_generation = NULL WHERE id = ?", id))
                .isInstanceOf(DataAccessException.class);
    }
}
