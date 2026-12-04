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

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V9MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long userId;
    private Long storeId;
    private Long memberId;
    private Long scheduleId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v9@test.com', '직원', '01000000000', 'ACTIVE', NOW(6), NOW(6))
                """);
        userId = lastId();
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
    void correctionModeDefaultsToImmediateAndIsLimited() {
        assertThat(jdbcTemplate.queryForObject(
                "SELECT attendance_correction_mode FROM stores WHERE id = ?", String.class, storeId))
                .isEqualTo("IMMEDIATE");
        assertThatCode(() -> jdbcTemplate.update(
                "UPDATE stores SET attendance_correction_mode = 'APPROVAL' WHERE id = ?", storeId))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE stores SET attendance_correction_mode = 'AUTO' WHERE id = ?", storeId))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void punchKeepsOriginalAndManualHasNone() {
        assertThatCode(() -> punch(null, "2030-01-06 09:00:00", "2030-01-06 18:00:00")).doesNotThrowAnyException();
        assertThatCode(() -> manual(null, "2030-01-05 09:00:00", "2030-01-05 18:00:00")).doesNotThrowAnyException();

        // 버튼 기록은 원본 출근이 필수
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO attendance_records (store_id, store_member_id, source, effective_clock_in_at,
                    late_grace_minutes, early_leave_grace_minutes, created_at, updated_at)
                VALUES (?, ?, 'PUNCH', '2030-01-04 09:00:00', 5, 5, NOW(6), NOW(6))
                """, storeId, memberId)).isInstanceOf(DataAccessException.class);
        // 추가 기록은 원본이 없어야 하고 반영 퇴근이 필수
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO attendance_records (store_id, store_member_id, source, clock_in_at, effective_clock_in_at,
                    effective_clock_out_at, late_grace_minutes, early_leave_grace_minutes, created_at, updated_at)
                VALUES (?, ?, 'MANUAL', '2030-01-03 09:00:00', '2030-01-03 09:00:00', '2030-01-03 18:00:00',
                    5, 5, NOW(6), NOW(6))
                """, storeId, memberId)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> manual(null, "2030-01-02 09:00:00", null)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> manual(null, "2030-01-01 09:00:00", "2029-12-31 18:00:00"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void openRecordFollowsEffectiveClockOutAndVoid() {
        Long open = punch(null, "2030-01-07 09:00:00", null);
        // 반영 퇴근이 들어간(수정된) 기록은 원본 퇴근이 비어 있어도 열린 기록이 아니다
        jdbcTemplate.update("UPDATE attendance_records SET effective_clock_out_at = '2030-01-07 18:00:00' WHERE id = ?", open);
        assertThatCode(() -> punch(null, "2030-01-08 09:00:00", null)).doesNotThrowAnyException();

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance_records WHERE open_member_id = ?", Integer.class, memberId)).isEqualTo(1);
        assertThatThrownBy(() -> punch(null, "2030-01-09 09:00:00", null)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void onlyOneActiveRecordPerScheduleButVoidedOnesDoNotCount() {
        Long added = manual(scheduleId, "2030-01-07 09:00:00", "2030-01-07 18:00:00");
        assertThatThrownBy(() -> manual(scheduleId, "2030-01-07 09:10:00", "2030-01-07 18:00:00"))
                .isInstanceOf(DuplicateKeyException.class);

        jdbcTemplate.update("UPDATE attendance_records SET voided_at = NOW(6), voided_by = ? WHERE id = ?", userId, added);

        assertThatCode(() -> manual(scheduleId, "2030-01-07 09:10:00", "2030-01-07 18:00:00"))
                .doesNotThrowAnyException();
        // 무효 기록도 일정을 가리키므로 일정은 지울 수 없다
        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM work_schedules WHERE id = ?", scheduleId))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void onlyManualRecordsCanBeVoidedWithActor() {
        Long punched = punch(null, "2030-01-06 09:00:00", "2030-01-06 18:00:00");
        Long added = manual(null, "2030-01-05 09:00:00", "2030-01-05 18:00:00");

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE attendance_records SET voided_at = NOW(6), voided_by = ? WHERE id = ?", userId, punched))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE attendance_records SET voided_at = NOW(6) WHERE id = ?", added))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void onePendingRequestPerRecord() {
        Long record = punch(null, "2030-01-06 09:00:00", "2030-01-06 18:00:00");
        Long first = request("EDIT", record, null, "PENDING");

        assertThatThrownBy(() -> request("EDIT", record, null, "PENDING")).isInstanceOf(DuplicateKeyException.class);

        jdbcTemplate.update("UPDATE attendance_correction_requests SET status = 'REJECTED', decided_by = ?, "
                + "decided_at = NOW(6) WHERE id = ?", userId, first);
        assertThatCode(() -> request("EDIT", record, null, "PENDING")).doesNotThrowAnyException();
    }

    @Test
    void onePendingAddPerSchedule() {
        request("ADD", null, scheduleId, "PENDING");

        assertThatThrownBy(() -> request("ADD", null, scheduleId, "PENDING")).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void requestRecordAndDecisionMustBeConsistent() {
        Long record = punch(null, "2030-01-06 09:00:00", "2030-01-06 18:00:00");

        // EDIT는 기록 필수, ADD는 승인됐을 때만 기록이 있다
        assertThatThrownBy(() -> request("EDIT", null, null, "PENDING")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> request("ADD", record, null, "PENDING")).isInstanceOf(DataAccessException.class);
        // 결정된 요청은 결정자·시각이 있어야 한다
        assertThatThrownBy(() -> request("EDIT", record, null, "APPROVED")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO attendance_correction_requests (store_id, store_member_id, type, attendance_record_id,
                    requested_clock_in_at, requested_clock_out_at, attributed_date, original_attributed_date, status,
                    pending_reason, requested_by, requested_at, created_at, updated_at)
                VALUES (?, ?, 'EDIT', ?, '2030-01-06 18:00:00', '2030-01-06 09:00:00', '2030-01-06', '2030-01-06',
                    'PENDING', 'APPROVAL_MODE', ?, NOW(6), NOW(6), NOW(6))
                """, storeId, memberId, record, userId)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void historyNeedsRecordOrRequest() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO attendance_record_histories (store_id, store_member_id, action, actor_user_id, actor_role,
                    correction_mode, occurred_at, created_at, updated_at)
                VALUES (?, ?, 'EDITED', ?, 'OWNER', 'IMMEDIATE', NOW(6), NOW(6), NOW(6))
                """, storeId, memberId, userId)).isInstanceOf(DataAccessException.class);
    }

    private Long punch(Long schedule, String clockIn, String clockOut) {
        jdbcTemplate.update("""
                INSERT INTO attendance_records (store_id, store_member_id, schedule_id, source, clock_in_at,
                    clock_out_at, effective_clock_in_at, effective_clock_out_at, late_grace_minutes,
                    early_leave_grace_minutes, created_at, updated_at)
                VALUES (?, ?, ?, 'PUNCH', ?, ?, ?, ?, 5, 5, NOW(6), NOW(6))
                """, storeId, memberId, schedule, clockIn, clockOut, clockIn, clockOut);
        return lastId();
    }

    private Long manual(Long schedule, String clockIn, String clockOut) {
        jdbcTemplate.update("""
                INSERT INTO attendance_records (store_id, store_member_id, schedule_id, source, effective_clock_in_at,
                    effective_clock_out_at, late_grace_minutes, early_leave_grace_minutes, created_at, updated_at)
                VALUES (?, ?, ?, 'MANUAL', ?, ?, 5, 5, NOW(6), NOW(6))
                """, storeId, memberId, schedule, clockIn, clockOut);
        return lastId();
    }

    private Long request(String type, Long record, Long schedule, String status) {
        jdbcTemplate.update("""
                INSERT INTO attendance_correction_requests (store_id, store_member_id, type, attendance_record_id,
                    schedule_id, requested_clock_in_at, requested_clock_out_at, attributed_date,
                    original_attributed_date, status, pending_reason, requested_by, requested_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, '2030-01-07 09:00:00', '2030-01-07 18:00:00', '2030-01-07', '2030-01-07',
                    ?, 'APPROVAL_MODE', ?, NOW(6), NOW(6), NOW(6))
                """, storeId, memberId, type, record, schedule, status, userId);
        return lastId();
    }

    private Long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
