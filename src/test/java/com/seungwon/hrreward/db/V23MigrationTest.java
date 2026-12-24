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

// V23 (보호자 연결·연결 코드): 같은 학생·보호자 활성 연결 1개(해제 뒤 다시 연결 가능), 해제 기록 CHECK,
// 학생당 미사용 코드 1개(쓰거나 폐기하면 새 코드 가능), 코드 해시 UNIQUE, 사용 기록 CHECK (위반은 모두 DataAccessException)
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V23MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long managerId;
    private Long guardianId;
    private Long studentId;

    @BeforeEach
    void setUp() {
        managerId = insertUser("v23-manager@test.com");
        guardianId = insertUser("v23-guardian@test.com");
        jdbcTemplate.update("""
                INSERT INTO stores (name, type, status, created_at, updated_at)
                VALUES ('학원', 'ACADEMY', 'ACTIVE', NOW(6), NOW(6))
                """);
        Long storeId = lastId();
        jdbcTemplate.update("""
                INSERT INTO students (store_id, name, grade, status, point_balance, created_by, created_at, updated_at)
                VALUES (?, '김민준', 'E3', 'PENDING_CONSENT', 0, ?, NOW(6), NOW(6))
                """, storeId, managerId);
        studentId = lastId();
    }

    @Test
    void oneActiveLinkPerStudentAndGuardianButRelinkAfterRevoke() {
        Long first = insertLink();
        assertThat(jdbcTemplate.queryForObject("SELECT active_key FROM guardian_links WHERE id = ?", String.class,
                first)).isEqualTo(studentId + ":" + guardianId);
        assertThatThrownBy(this::insertLink).isInstanceOf(DataAccessException.class);

        jdbcTemplate.update("""
                UPDATE guardian_links SET status = 'REVOKED', revoked_at = NOW(6), revoke_source = 'GUARDIAN'
                WHERE id = ?
                """, first);
        assertThat(jdbcTemplate.queryForObject("SELECT active_key FROM guardian_links WHERE id = ?", String.class,
                first)).isNull();
        insertLink();
    }

    @Test
    void revokedLinkNeedsTimeAndSourceAndAcademyRevokeNeedsWho() {
        Long link = insertLink();

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE guardian_links SET status = 'REVOKED' WHERE id = ?", link))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                UPDATE guardian_links SET status = 'REVOKED', revoked_at = NOW(6), revoke_source = 'ACADEMY'
                WHERE id = ?
                """, link)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                UPDATE guardian_links SET status = 'REVOKED', revoked_at = NOW(6), revoke_source = 'SOMEONE'
                WHERE id = ?
                """, link)).isInstanceOf(DataAccessException.class);

        jdbcTemplate.update("""
                UPDATE guardian_links SET status = 'REVOKED', revoked_at = NOW(6), revoke_source = 'ACADEMY',
                                          revoked_by = ? WHERE id = ?
                """, managerId, link);
    }

    @Test
    void oneOpenCodePerStudentUntilUsedOrRevoked() {
        Long first = insertCode("a".repeat(64));
        assertThatThrownBy(() -> insertCode("b".repeat(64))).isInstanceOf(DataAccessException.class);

        jdbcTemplate.update("UPDATE student_link_codes SET revoked_at = NOW(6) WHERE id = ?", first);
        Long second = insertCode("b".repeat(64));
        jdbcTemplate.update("UPDATE student_link_codes SET used_at = NOW(6), used_by = ? WHERE id = ?", guardianId,
                second);
        insertCode("c".repeat(64));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_link_codes WHERE open_student_id = ?", Integer.class, studentId))
                .isEqualTo(1);
    }

    @Test
    void codeHashIsUniqueAndUseRecordsWhoAndCannotAlsoBeRevoked() {
        Long code = insertCode("a".repeat(64));
        jdbcTemplate.update("UPDATE student_link_codes SET revoked_at = NOW(6) WHERE id = ?", code);
        assertThatThrownBy(() -> insertCode("a".repeat(64))).isInstanceOf(DataAccessException.class);

        Long open = insertCode("d".repeat(64));
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE student_link_codes SET used_at = NOW(6) WHERE id = ?", open))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE student_link_codes SET used_at = NOW(6), used_by = ? WHERE id = ?", guardianId, code))
                .isInstanceOf(DataAccessException.class);
    }

    private Long insertLink() {
        jdbcTemplate.update("""
                INSERT INTO guardian_links (student_id, user_id, status, linked_at, created_at, updated_at)
                VALUES (?, ?, 'ACTIVE', NOW(6), NOW(6), NOW(6))
                """, studentId, guardianId);
        return lastId();
    }

    private Long insertCode(String hash) {
        jdbcTemplate.update("""
                INSERT INTO student_link_codes (student_id, code_hash, expires_at, created_by, created_at)
                VALUES (?, ?, NOW(6) + INTERVAL 7 DAY, ?, NOW(6))
                """, studentId, hash, managerId);
        return lastId();
    }

    private Long insertUser(String email) {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES (?, '사용자', '01000000000', 'ACTIVE', NOW(6), NOW(6))
                """, email);
        return lastId();
    }

    private Long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
