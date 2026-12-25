package com.seungwon.hrreward.db;

import com.seungwon.hrreward.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// V24 (익명 철회 기록): 학원·방식·문안 버전·철회 시각·파기 시각만 있고, 학생·보호자를 알아볼 수 있는 컬럼은 없다.
// 방식은 PAPER/APP만 (위반은 DataAccessException)
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V24MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long storeId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO stores (name, type, status, created_at, updated_at)
                VALUES ('학원', 'ACADEMY', 'ACTIVE', NOW(6), NOW(6))
                """);
        storeId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    @Test
    void holdsNoColumnThatIdentifiesAStudentOrGuardian() {
        assertThat(jdbcTemplate.queryForList("""
                SELECT column_name FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'consent_withdrawal_records'
                ORDER BY ordinal_position
                """, String.class))
                .containsExactly("id", "store_id", "method", "form_version", "withdrawn_at", "purged_at", "created_at");
    }

    @Test
    void methodIsPaperOrApp() {
        insert("PAPER");
        insert("APP");
        assertThatThrownBy(() -> insert("PHONE")).isInstanceOf(DataAccessException.class);
    }

    private void insert(String method) {
        jdbcTemplate.update("""
                INSERT INTO consent_withdrawal_records (store_id, method, form_version, withdrawn_at, purged_at, created_at)
                VALUES (?, ?, '2026-12-v3', '2027-04-01 10:00:00', '2027-04-02 03:30:00', NOW(6))
                """, storeId, method);
    }
}
