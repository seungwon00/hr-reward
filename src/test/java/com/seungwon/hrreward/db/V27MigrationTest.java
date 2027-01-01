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

// V27 (학생 계정 관리): 법정대리인 동의 기록, 학생 연결 코드, 학생 본인 동의(APP_SELF). 위반은 DataAccessException
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V27MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long manager;
    private long child;
    private long studentId;

    @BeforeEach
    void setUp() {
        manager = insert("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('owner@test.com', '원장', '01012345678', 'ACTIVE', NOW(6), NOW(6))""");
        child = insert("""
                INSERT INTO users (account_type, child_origin, login_id, name, status, created_at, updated_at)
                VALUES ('CHILD', 'SELF', 'kid01', '학생', 'ACTIVE', NOW(6), NOW(6))""");
        long storeId = insert("""
                INSERT INTO stores (name, type, status, created_at, updated_at)
                VALUES ('학원', 'ACADEMY', 'ACTIVE', NOW(6), NOW(6))""");
        studentId = insert("""
                INSERT INTO students (store_id, name, grade, status, created_by, created_at, updated_at)
                VALUES (%d, '김민준', 'M2', 'PENDING_CONSENT', %d, NOW(6), NOW(6))""".formatted(storeId, manager));
    }

    @Test
    void selfConsentRecordsBothAgeConfirmations() {
        insertConsent("GRANT", "APP_SELF", null, child, manager, "NOW(6)");

        assertThatThrownBy(() -> insertConsent("GRANT", "APP_SELF", null, null, manager, "NOW(6)"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertConsent("GRANT", "APP_SELF", null, child, null, "NOW(6)"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertConsent("GRANT", "APP_SELF", null, child, manager, "NULL"))
                .isInstanceOf(DataAccessException.class);
        // 본인 동의는 가입 때 한 번, 철회 기록은 없다 (계정 삭제로 끝난다)
        assertThatThrownBy(() -> insertConsent("WITHDRAW", "APP_SELF", null, child, manager, "NOW(6)"))
                .isInstanceOf(DataAccessException.class);
        // 보호자 칸과 섞이지 않는다
        assertThatThrownBy(() -> insertConsent("GRANT", "APP_SELF", manager, child, manager, "NOW(6)"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void academyConsentsKeepTheirRulesAndHaveNoSelfColumns() {
        insertConsent("GRANT", "APP", manager, null, null, "NULL");
        jdbcTemplate.update("""
                INSERT INTO student_consents (student_id, kind, method, consent_version, guardian_name, recorded_by,
                                              occurred_at, created_at)
                VALUES (?, 'GRANT', 'PAPER', '2026-12-v3', '김보호', ?, NOW(6), NOW(6))""", studentId, manager);

        assertThatThrownBy(() -> insertConsent("GRANT", "APP", manager, child, null, "NULL"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertConsent("GRANT", "APP", manager, null, manager, "NULL"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertConsent("GRANT", "PHONE", manager, null, null, "NULL"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void linkCodeIsUniqueAndOneOpenPerStudent() {
        insertCode("a".repeat(64), "NULL", "NULL", "NULL");
        insertCode("b".repeat(64), "NOW(6)", String.valueOf(child), "NULL");
        insertCode("c".repeat(64), "NULL", "NULL", "NOW(6)");

        assertThatThrownBy(() -> insertCode("d".repeat(64), "NULL", "NULL", "NULL"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertCode("a".repeat(64), "NOW(6)", String.valueOf(child), "NULL"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void linkCodeUseAndCloseAreConsistent() {
        assertThatThrownBy(() -> insertCode("a".repeat(64), "NOW(6)", "NULL", "NULL"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertCode("a".repeat(64), "NULL", String.valueOf(child), "NULL"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertCode("a".repeat(64), "NOW(6)", String.valueOf(child), "NOW(6)"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void guardianConsentForAStudentAccountPointsToAllThree() {
        jdbcTemplate.update("""
                INSERT INTO child_account_guardians (child_user_id, guardian_user_id, student_id, consent_version,
                                                     agreed_at, created_at)
                VALUES (?, ?, ?, 'SA-G-1', NOW(6), NOW(6))""", child, manager, studentId);

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO child_account_guardians (child_user_id, guardian_user_id, student_id, consent_version,
                                                     agreed_at, created_at)
                VALUES (?, ?, 999999, 'SA-G-1', NOW(6), NOW(6))""", child, manager))
                .isInstanceOf(DataAccessException.class);
    }

    private long insert(String sql) {
        jdbcTemplate.update(sql);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void insertConsent(String kind, String method, Long guardian, Long self, Long ageConfirmedBy,
                               String selfConfirmedAt) {
        jdbcTemplate.update("""
                INSERT INTO student_consents (student_id, kind, method, consent_version, guardian_user_id, self_user_id,
                                              age_confirmed_by, self_age_confirmed_at, occurred_at, created_at)
                VALUES (?, ?, ?, 'SA-S-1', ?, ?, ?, %s, NOW(6), NOW(6))""".formatted(selfConfirmedAt),
                studentId, kind, method, guardian, self, ageConfirmedBy);
    }

    private void insertCode(String hash, String usedAt, String usedBy, String revokedAt) {
        jdbcTemplate.update("""
                INSERT INTO student_account_link_codes (student_id, code_hash, expires_at, used_at, used_by, revoked_at,
                                                        created_by, age_confirmed_at, created_at)
                VALUES (?, ?, NOW(6) + INTERVAL 7 DAY, %s, %s, %s, ?, NOW(6), NOW(6))"""
                .formatted(usedAt, usedBy, revokedAt), studentId, hash, manager);
    }
}
