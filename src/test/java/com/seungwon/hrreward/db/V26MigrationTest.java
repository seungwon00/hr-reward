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

// V26 (학생 계정 인증): users에 계정 종류·만든 주체·로그인 ID, email·phone은 일반 계정만, students.user_id.
// 위반은 DataAccessException
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V26MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void existingStyleInsertIsAStandardAccount() {
        // 기존 테스트·데이터처럼 새 컬럼 없이 넣으면 STANDARD
        long id = insertStandard("user@test.com");

        assertThat(jdbcTemplate.queryForMap("SELECT account_type, child_origin, login_id FROM users WHERE id = ?", id))
                .containsEntry("account_type", "STANDARD")
                .containsEntry("child_origin", null)
                .containsEntry("login_id", null);
    }

    @Test
    void childAccountHasLoginIdAndNoEmailOrPhone() {
        insertChild("kid01", "GUARDIAN", "ACTIVE");
        insertChild("kid02", "SELF", "SUSPENDED");

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE account_type = 'CHILD'", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void childAccountCannotHaveEmailPhoneOrEmailVerification() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO users (account_type, child_origin, login_id, email, name, status, created_at, updated_at)
                VALUES ('CHILD', 'GUARDIAN', 'kid01', 'kid@test.com', '학생', 'ACTIVE', NOW(6), NOW(6))
                """)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO users (account_type, child_origin, login_id, phone, name, status, created_at, updated_at)
                VALUES ('CHILD', 'GUARDIAN', 'kid01', '01012345678', '학생', 'ACTIVE', NOW(6), NOW(6))
                """)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO users (account_type, child_origin, login_id, name, status, email_verified_at,
                                   created_at, updated_at)
                VALUES ('CHILD', 'GUARDIAN', 'kid01', '학생', 'ACTIVE', NOW(6), NOW(6), NOW(6))
                """)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void childAccountNeedsOriginAndLoginIdUnlessWithdrawn() {
        assertThatThrownBy(() -> insertChild("kid01", null, "ACTIVE")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertChild("kid01", "PARENT", "ACTIVE")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertChild(null, "GUARDIAN", "ACTIVE")).isInstanceOf(DataAccessException.class);
        // 삭제(익명화)한 학생 계정은 로그인 ID를 비워 다시 쓸 수 있게 한다
        insertChild(null, "GUARDIAN", "WITHDRAWN");
    }

    @Test
    void standardAccountNeedsEmailAndPhoneAndNoChildColumns() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO users (name, phone, status, created_at, updated_at)
                VALUES ('홍길동', '01012345678', 'ACTIVE', NOW(6), NOW(6))
                """)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO users (email, name, status, created_at, updated_at)
                VALUES ('user@test.com', '홍길동', 'ACTIVE', NOW(6), NOW(6))
                """)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO users (child_origin, email, name, phone, status, created_at, updated_at)
                VALUES ('SELF', 'user@test.com', '홍길동', '01012345678', 'ACTIVE', NOW(6), NOW(6))
                """)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO users (login_id, email, name, phone, status, created_at, updated_at)
                VALUES ('user01', 'user@test.com', '홍길동', '01012345678', 'ACTIVE', NOW(6), NOW(6))
                """)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO users (account_type, email, name, phone, status, created_at, updated_at)
                VALUES ('ADMIN', 'user@test.com', '홍길동', '01012345678', 'ACTIVE', NOW(6), NOW(6))
                """)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void loginIdIsUniqueAndManyAccountsMayHaveNoEmail() {
        insertChild("kid01", "GUARDIAN", "ACTIVE");
        insertChild("kid02", "GUARDIAN", "ACTIVE");

        assertThatThrownBy(() -> insertChild("kid01", "SELF", "ACTIVE")).isInstanceOf(DataAccessException.class);
    }

    @Test
    void loginIdIsFourToTwentyLowercaseLettersOrDigits() {
        insertChild("kid01", "GUARDIAN", "ACTIVE");
        insertChild("a".repeat(20), "GUARDIAN", "ACTIVE");

        assertThatThrownBy(() -> insertChild("Kid02", "GUARDIAN", "ACTIVE")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertChild("ki@d1", "GUARDIAN", "ACTIVE")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertChild("abc", "GUARDIAN", "ACTIVE")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertChild("b".repeat(21), "GUARDIAN", "ACTIVE"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertChild("kid_02", "GUARDIAN", "ACTIVE")).isInstanceOf(DataAccessException.class);
    }

    @Test
    void studentHasAtMostOneAccountAndAnAccountBelongsToOneStudent() {
        long owner = insertStandard("owner@test.com");
        jdbcTemplate.update("""
                INSERT INTO stores (name, type, status, created_at, updated_at)
                VALUES ('학원', 'ACADEMY', 'ACTIVE', NOW(6), NOW(6))
                """);
        long storeId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        long child = insertChild("kid01", "GUARDIAN", "ACTIVE");

        insertStudent(storeId, owner, child);
        insertStudent(storeId, owner, null);
        insertStudent(storeId, owner, null);

        assertThatThrownBy(() -> insertStudent(storeId, owner, child)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertStudent(storeId, owner, 999_999L)).isInstanceOf(DataAccessException.class);
    }

    private long insertStandard(String email) {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES (?, '홍길동', '01012345678', 'ACTIVE', NOW(6), NOW(6))
                """, email);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private long insertChild(String loginId, String origin, String status) {
        jdbcTemplate.update("""
                INSERT INTO users (account_type, child_origin, login_id, name, status, created_at, updated_at)
                VALUES ('CHILD', ?, ?, '학생', ?, NOW(6), NOW(6))
                """, origin, loginId, status);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void insertStudent(long storeId, long createdBy, Long userId) {
        jdbcTemplate.update("""
                INSERT INTO students (store_id, user_id, name, grade, status, created_by, created_at, updated_at)
                VALUES (?, ?, '김민준', 'M1', 'PENDING_CONSENT', ?, NOW(6), NOW(6))
                """, storeId, userId, createdBy);
    }
}
