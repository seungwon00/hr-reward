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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V4MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long storeId;
    private Long memberId;
    private Long scheduleId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v4@test.com', '직원', '01000000000', 'ACTIVE', NOW(6), NOW(6))
                """);
        Long userId = lastId();
        jdbcTemplate.update("INSERT INTO stores (name, status, created_at, updated_at) VALUES ('매장', 'ACTIVE', NOW(6), NOW(6))");
        storeId = lastId();
        jdbcTemplate.update("""
                INSERT INTO store_members (store_id, user_id, role, status, created_at, updated_at)
                VALUES (?, ?, 'EMPLOYEE', 'ACTIVE', NOW(6), NOW(6))
                """, storeId, userId);
        memberId = lastId();
        jdbcTemplate.update("""
                INSERT INTO work_schedules (store_id, store_member_id, start_at, end_at, break_minutes, created_at, updated_at)
                VALUES (?, ?, '2030-01-07 09:00:00', '2030-01-07 18:00:00', 60, NOW(6), NOW(6))
                """, storeId, memberId);
        scheduleId = lastId();
    }

    @Test
    void storeGraceDefaultsToFiveAndIsLimited() {
        assertThat(jdbcTemplate.queryForMap(
                "SELECT late_grace_minutes, early_leave_grace_minutes FROM stores WHERE id = ?", storeId))
                .containsEntry("late_grace_minutes", 5)
                .containsEntry("early_leave_grace_minutes", 5);
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE stores SET late_grace_minutes = 61 WHERE id = ?", storeId))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void onlyOneOpenRecordPerMember() {
        insertRecord(null, "2030-01-07 09:00:00", null, null);

        assertThatThrownBy(() -> insertRecord(null, "2030-01-07 10:00:00", null, null))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void closedRecordsDoNotCountAsOpen() {
        insertRecord(null, "2030-01-06 09:00:00", "2030-01-06 18:00:00", null);
        insertRecord(null, "2030-01-05 09:00:00", null, "2030-01-06 08:00:00");
        insertRecord(null, "2030-01-07 09:00:00", null, null);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance_records WHERE open_member_id = ?", Integer.class, memberId)).isEqualTo(1);
    }

    @Test
    void oneRecordPerSchedule() {
        insertRecord(scheduleId, "2030-01-07 09:00:00", "2030-01-07 12:00:00", null);

        assertThatThrownBy(() -> insertRecord(scheduleId, "2030-01-07 13:00:00", null, null))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void linkedScheduleCannotBeDeleted() {
        insertRecord(scheduleId, "2030-01-07 09:00:00", null, null);

        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM work_schedules WHERE id = ?", scheduleId))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void clockOutMustNotPrecedeClockInAndClosesOnlyOnce() {
        assertThatThrownBy(() -> insertRecord(null, "2030-01-07 09:00:00", "2030-01-07 08:59:00", null))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertRecord(null, "2030-01-07 09:00:00", "2030-01-07 18:00:00", "2030-01-08 00:00:00"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void recordGraceSnapshotIsLimited() {
        insertRecord(null, "2030-01-06 09:00:00", "2030-01-06 18:00:00", null);
        Long recordId = lastId();

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE attendance_records SET late_grace_minutes = 61 WHERE id = ?", recordId))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE attendance_records SET early_leave_grace_minutes = -1 WHERE id = ?", recordId))
                .isInstanceOf(DataAccessException.class);
    }

    // V9부터 반영 시각(effective_*)이 필수라 원본과 같은 값으로 넣는다
    private void insertRecord(Long scheduleId, String clockIn, String clockOut, String missed) {
        jdbcTemplate.update("""
                INSERT INTO attendance_records
                    (store_id, store_member_id, schedule_id, clock_in_at, clock_out_at, missed_clock_out_at,
                     effective_clock_in_at, effective_clock_out_at,
                     late_grace_minutes, early_leave_grace_minutes, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 5, 5, NOW(6), NOW(6))
                """, storeId, memberId, scheduleId, clockIn, clockOut, missed, clockIn, clockOut);
    }

    private Long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
