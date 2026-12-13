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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// V12 shift_swap_requests가 실제 MySQL(Testcontainers)에 적용되고 제약이 동작하는지
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V12MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long userId;
    private Long storeId;
    private Long memberId;
    private Long otherMemberId;
    private Long scheduleId;

    @BeforeEach
    void setUp() {
        userId = insertUser("v12a@test.com");
        Long otherUserId = insertUser("v12b@test.com");
        jdbcTemplate.update("INSERT INTO stores (name, status, created_at, updated_at) VALUES ('매장', 'ACTIVE', NOW(6), NOW(6))");
        storeId = lastId();
        memberId = insertMember(userId);
        otherMemberId = insertMember(otherUserId);
        jdbcTemplate.update("""
                INSERT INTO work_schedules (store_id, store_member_id, start_at, end_at, break_minutes, created_at, updated_at)
                VALUES (?, ?, '2030-01-07 09:00:00', '2030-01-07 18:00:00', 60, NOW(6), NOW(6))
                """, storeId, memberId);
        scheduleId = lastId();
    }

    @Test
    void onlyOneOpenRequestPerSchedule() {
        Long first = open(scheduleId);
        assertThatThrownBy(() -> open(scheduleId)).isInstanceOf(DuplicateKeyException.class);

        jdbcTemplate.update("""
                UPDATE shift_swap_requests SET status = 'CANCELLED', cancelled_at = NOW(6), cancel_reason = 'USER'
                WHERE id = ?""", first);

        assertThatCode(() -> open(scheduleId)).doesNotThrowAnyException();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM shift_swap_requests WHERE open_schedule_id = ?", Integer.class, scheduleId))
                .isEqualTo(1);
    }

    @Test
    void scheduleCannotBeDeletedWhileReferencedButCanAfterDetach() {
        Long request = open(scheduleId);

        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM work_schedules WHERE id = ?", scheduleId))
                .isInstanceOf(DataAccessException.class);

        jdbcTemplate.update("""
                UPDATE shift_swap_requests SET status = 'CANCELLED', cancelled_at = NOW(6),
                    cancel_reason = 'SCHEDULE_DELETED', schedule_id = NULL WHERE id = ?""", request);
        assertThatCode(() -> jdbcTemplate.update("DELETE FROM work_schedules WHERE id = ?", scheduleId))
                .doesNotThrowAnyException();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT shift_start_at IS NOT NULL FROM shift_swap_requests WHERE id = ?", Boolean.class, request))
                .isTrue();
    }

    @Test
    void takenNeedsTakerOtherThanOriginal() {
        Long request = open(scheduleId);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE shift_swap_requests SET status = 'TAKEN' WHERE id = ?", request))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE shift_swap_requests SET status = 'TAKEN', taker_member_id = ?, taken_at = NOW(6) WHERE id = ?",
                memberId, request)).isInstanceOf(DataAccessException.class);
        assertThatCode(() -> jdbcTemplate.update(
                "UPDATE shift_swap_requests SET status = 'TAKEN', taker_member_id = ?, taken_at = NOW(6) WHERE id = ?",
                otherMemberId, request)).doesNotThrowAnyException();
        // 확정되면 열린 요청이 아니므로 다시 올릴 수 있다
        assertThatCode(() -> open(scheduleId)).doesNotThrowAnyException();
    }

    @Test
    void eventColumnsFollowStatus() {
        Long request = open(scheduleId);

        // 취소는 시각과 사유가 함께, 취소한 사람은 없어도 된다(자동 취소)
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE shift_swap_requests SET status = 'CANCELLED', cancelled_at = NOW(6) WHERE id = ?", request))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                UPDATE shift_swap_requests SET status = 'CANCELLED', cancelled_at = NOW(6), cancel_reason = 'BORED'
                WHERE id = ?""", request)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE shift_swap_requests SET status = 'EXPIRED' WHERE id = ?", request))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE shift_swap_requests SET status = 'DONE' WHERE id = ?", request))
                .isInstanceOf(DataAccessException.class);
        assertThatCode(() -> jdbcTemplate.update("""
                UPDATE shift_swap_requests SET status = 'EXPIRED', expired_at = shift_start_at WHERE id = ?""", request))
                .doesNotThrowAnyException();
    }

    @Test
    void revertedNeedsActorAndTaker() {
        Long request = open(scheduleId);
        jdbcTemplate.update(
                "UPDATE shift_swap_requests SET status = 'TAKEN', taker_member_id = ?, taken_at = NOW(6) WHERE id = ?",
                otherMemberId, request);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE shift_swap_requests SET status = 'REVERTED', reverted_at = NOW(6) WHERE id = ?", request))
                .isInstanceOf(DataAccessException.class);
        assertThatCode(() -> jdbcTemplate.update(
                "UPDATE shift_swap_requests SET status = 'REVERTED', reverted_at = NOW(6), reverted_by = ? WHERE id = ?",
                userId, request)).doesNotThrowAnyException();
    }

    private Long open(Long schedule) {
        jdbcTemplate.update("""
                INSERT INTO shift_swap_requests (store_id, schedule_id, shift_start_at, shift_end_at, shift_break_minutes,
                    original_member_id, status, requested_by, requested_at, created_at, updated_at)
                VALUES (?, ?, '2030-01-07 09:00:00', '2030-01-07 18:00:00', 60, ?, 'OPEN', ?, NOW(6), NOW(6), NOW(6))
                """, storeId, schedule, memberId, userId);
        return lastId();
    }

    private Long insertUser(String email) {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES (?, '직원', '01000000000', 'ACTIVE', NOW(6), NOW(6))
                """, email);
        return lastId();
    }

    private Long insertMember(Long user) {
        jdbcTemplate.update("""
                INSERT INTO store_members (store_id, user_id, role, status, created_at, updated_at)
                VALUES (?, ?, 'EMPLOYEE', 'ACTIVE', NOW(6), NOW(6))
                """, storeId, user);
        return lastId();
    }

    private Long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
