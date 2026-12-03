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

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V5MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long userId;
    private Long storeId;
    private Long memberId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v5@test.com', '사장', '01000000000', 'ACTIVE', NOW(6), NOW(6))
                """);
        userId = lastId();
        jdbcTemplate.update("INSERT INTO stores (name, status, created_at, updated_at) VALUES ('매장', 'ACTIVE', NOW(6), NOW(6))");
        storeId = lastId();
        jdbcTemplate.update("""
                INSERT INTO store_members (store_id, user_id, role, status, created_at, updated_at)
                VALUES (?, ?, 'OWNER', 'ACTIVE', NOW(6), NOW(6))
                """, storeId, userId);
        memberId = lastId();
    }

    @Test
    void onlyOneActiveClosingPerPeriod() {
        insertClosing("2030-01-01", "2030-01-31", null);

        assertThatThrownBy(() -> insertClosing("2030-01-01", "2030-01-31", null))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void cancelledClosingsDoNotBlockNewClosing() {
        insertClosing("2030-01-01", "2030-01-31", "2030-02-02 10:00:00");
        insertClosing("2030-01-01", "2030-01-31", "2030-02-03 10:00:00");

        assertThatCode(() -> insertClosing("2030-01-01", "2030-01-31", null)).doesNotThrowAnyException();
    }

    @Test
    void cancelRequiresBothWhoAndWhen() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO attendance_closings
                    (store_id, period_start, period_end, closed_by, closed_at, cancelled_by, created_at, updated_at)
                VALUES (?, '2030-01-01', '2030-01-31', ?, NOW(6), ?, NOW(6), NOW(6))
                """, storeId, userId, userId)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void periodEndMustNotPrecedeStart() {
        assertThatThrownBy(() -> insertClosing("2030-01-31", "2030-01-01", null))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void oneSummaryPerMemberAndNonNegativeCounts() {
        insertClosing("2030-01-01", "2030-01-31", null);
        Long closingId = lastId();
        insertSummary(closingId, 0);

        assertThatThrownBy(() -> insertSummary(closingId, 0)).isInstanceOf(DuplicateKeyException.class);
        jdbcTemplate.update("DELETE FROM attendance_closing_summaries WHERE closing_id = ?", closingId);
        assertThatThrownBy(() -> insertSummary(closingId, -1)).isInstanceOf(DataAccessException.class);
    }

    private void insertClosing(String start, String end, String cancelledAt) {
        jdbcTemplate.update("""
                INSERT INTO attendance_closings
                    (store_id, period_start, period_end, closed_by, closed_at, cancelled_by, cancelled_at,
                     created_at, updated_at)
                VALUES (?, ?, ?, ?, NOW(6), ?, ?, NOW(6), NOW(6))
                """, storeId, start, end, userId, cancelledAt == null ? null : userId, cancelledAt);
    }

    private void insertSummary(Long closingId, int workMinutes) {
        jdbcTemplate.update("""
                INSERT INTO attendance_closing_summaries
                    (closing_id, store_member_id, member_status, schedule_count, work_day_count, work_minutes,
                     late_count, early_leave_count, absent_count, missing_clock_out_count, unscheduled_count,
                     created_at, updated_at)
                VALUES (?, ?, 'ACTIVE', 0, 0, ?, 0, 0, 0, 0, 0, NOW(6), NOW(6))
                """, closingId, memberId, workMinutes);
    }

    private Long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
