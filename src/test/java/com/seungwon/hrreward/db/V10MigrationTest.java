package com.seungwon.hrreward.db;

import com.seungwon.hrreward.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V10MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long userId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v10@test.com', '직원', '01000000000', 'ACTIVE', NOW(6), NOW(6))
                """);
        userId = lastId();
    }

    @Test
    void newUsersAreUnverifiedByDefault() {
        assertThat(jdbcTemplate.queryForObject(
                "SELECT email_verified_at FROM users WHERE id = ?", Object.class, userId)).isNull();
    }

    @Test
    void initialTermsAreSeeded() {
        List<Map<String, Object>> terms = jdbcTemplate.queryForList(
                "SELECT type, version, required FROM terms WHERE version = '2026-12-01' ORDER BY type");

        assertThat(terms).extracting(t -> t.get("type")).containsExactly("PRIVACY", "SERVICE");
        assertThat(terms).extracting(t -> t.get("required")).containsOnly(true);
    }

    @Test
    void termsVersionIsUniquePerTypeAndTypeIsLimited() {
        assertThatThrownBy(() -> insertTerms("SERVICE", "2026-12-01")).isInstanceOf(DuplicateKeyException.class);
        assertThatCode(() -> insertTerms("SERVICE", "2027-01-01")).doesNotThrowAnyException();
        assertThatThrownBy(() -> insertTerms("MARKETING", "2027-01-01")).isInstanceOf(DataAccessException.class);
    }

    @Test
    void userAgreesToEachTermsVersionOnce() {
        Long termsId = jdbcTemplate.queryForObject(
                "SELECT id FROM terms WHERE type = 'SERVICE' AND version = '2026-12-01'", Long.class);

        agree(userId, termsId);

        assertThatThrownBy(() -> agree(userId, termsId)).isInstanceOf(DuplicateKeyException.class);
        assertThatThrownBy(() -> agree(userId, -1L)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> agree(-1L, termsId)).isInstanceOf(DataAccessException.class);
    }

    private void insertTerms(String type, String version) {
        jdbcTemplate.update("""
                INSERT INTO terms (type, version, title, required, effective_at, created_at)
                VALUES (?, ?, '약관', TRUE, NOW(6), NOW(6))
                """, type, version);
    }

    private void agree(Long user, Long terms) {
        jdbcTemplate.update(
                "INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at) VALUES (?, ?, NOW(6))", user, terms);
    }

    private Long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
