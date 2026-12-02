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

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V3MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long storeId;
    private Long memberId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v3@test.com', '직원', '01000000000', 'ACTIVE', NOW(6), NOW(6))
                """);
        Long userId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("""
                INSERT INTO stores (name, status, created_at, updated_at) VALUES ('매장', 'ACTIVE', NOW(6), NOW(6))
                """);
        storeId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("""
                INSERT INTO store_members (store_id, user_id, role, status, created_at, updated_at)
                VALUES (?, ?, 'EMPLOYEE', 'ACTIVE', NOW(6), NOW(6))
                """, storeId, userId);
        memberId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    @Test
    void overnightScheduleIsAllowed() {
        insertSchedule("2030-01-07 22:00:00", "2030-01-08 06:00:00");

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM work_schedules", Integer.class)).isEqualTo(1);
    }

    @Test
    void endMustBeAfterStart() {
        assertThatThrownBy(() -> insertSchedule("2030-01-07 09:00:00", "2030-01-07 09:00:00"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void scheduleRequiresExistingMember() {
        memberId = 999_999L;

        assertThatThrownBy(() -> insertSchedule("2030-01-07 09:00:00", "2030-01-07 18:00:00"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void breakMustBeShorterThanShift() {
        // 야간 근무 8시간(480분): 휴게 479분까지 허용
        insertSchedule("2030-01-07 22:00:00", "2030-01-08 06:00:00", 479);

        assertThatThrownBy(() -> insertSchedule("2030-01-08 22:00:00", "2030-01-09 06:00:00", 480))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertSchedule("2030-01-10 09:00:00", "2030-01-10 18:00:00", -1))
                .isInstanceOf(DataAccessException.class);
    }

    private void insertSchedule(String startAt, String endAt) {
        insertSchedule(startAt, endAt, 0);
    }

    private void insertSchedule(String startAt, String endAt, int breakMinutes) {
        jdbcTemplate.update("""
                INSERT INTO work_schedules (store_id, store_member_id, start_at, end_at, break_minutes, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, NOW(6), NOW(6))
                """, storeId, memberId, startAt, endAt, breakMinutes);
    }
}
