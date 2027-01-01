package com.seungwon.hrreward.db;

import com.seungwon.hrreward.TestcontainersConfiguration;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.mysql.MySQLContainer;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V13 (대타 마감·보상 연동). 기존 마감 행이 있는 DB에 V13을 적용해 기본값을 확인하려고,
 * 같은 MySQL 컨테이너에 빈 DB를 따로 만들어 V12까지 올린 뒤 데이터를 넣고 V13을 적용한다
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class V13MigrationTest {

    private static final String DATABASE = "v13_migration";

    // 컨테이너는 빈이 아니라 공유 static 인스턴스다 (TestcontainersConfiguration 주석)
    private final MySQLContainer mysql = TestcontainersConfiguration.MYSQL;

    @Test
    void existingClosingRowsGetZeroSwapCountsAndRulesKeepWorking() {
        SingleConnectionDataSource rootSource = dataSource("");
        JdbcTemplate root = new JdbcTemplate(rootSource);
        root.execute("DROP DATABASE IF EXISTS " + DATABASE);
        root.execute("CREATE DATABASE " + DATABASE);
        SingleConnectionDataSource dataSource = null;
        try {
            dataSource = dataSource(DATABASE);
            migrate(dataSource, "12");
            JdbcTemplate db = new JdbcTemplate(dataSource);
            Ids ids = insertClosedMonthWithPerfectRule(db);

            migrate(dataSource, "13");

            Map<String, Object> summary = db.queryForMap("""
                    SELECT schedule_count, swap_sent_count, swap_taken_count, swap_covered_count
                    FROM attendance_closing_summaries WHERE id = ?""", ids.summary());
            assertThat(summary).containsEntry("schedule_count", 3)
                    .containsEntry("swap_sent_count", 0)
                    .containsEntry("swap_taken_count", 0)
                    .containsEntry("swap_covered_count", 0);
            assertThat(db.queryForObject("SELECT min_cover_count FROM reward_rules WHERE id = ?", Integer.class,
                    ids.rule())).isNull();

            // 바뀐 CHECK: 대타 N회는 1~31, 유형마다 자기 조건 하나만
            assertThatCode(() -> insertRule(db, ids, "SHIFT_COVER", null, null, 1)).doesNotThrowAnyException();
            assertThatCode(() -> insertRule(db, ids, "SHIFT_COVER", null, null, 31)).doesNotThrowAnyException();
            assertThatThrownBy(() -> insertRule(db, ids, "SHIFT_COVER", null, null, 0))
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> insertRule(db, ids, "SHIFT_COVER", null, null, 32))
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> insertRule(db, ids, "SHIFT_COVER", null, null, null))
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> insertRule(db, ids, "SHIFT_COVER", 3, null, 3))
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> insertRule(db, ids, "PERFECT_ATTENDANCE", 3, null, 1))
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> insertRule(db, ids, "WORK_HOURS", null, 600, 1))
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> insertRule(db, ids, "BIRTHDAY", null, null, 1))
                    .isInstanceOf(DataAccessException.class);
            assertThatCode(() -> insertRule(db, ids, "WORK_HOURS", null, 600, null)).doesNotThrowAnyException();

            // 완료는 받은 건수를 넘을 수 없다
            assertThatThrownBy(() -> db.update(
                    "UPDATE attendance_closing_summaries SET swap_covered_count = 1 WHERE id = ?", ids.summary()))
                    .isInstanceOf(DataAccessException.class);
            assertThatCode(() -> db.update("""
                    UPDATE attendance_closing_summaries SET swap_taken_count = 1, swap_covered_count = 1
                    WHERE id = ?""", ids.summary())).doesNotThrowAnyException();
        } finally {
            if (dataSource != null) {
                dataSource.destroy();
            }
            root.execute("DROP DATABASE IF EXISTS " + DATABASE);
            rootSource.destroy();
        }
    }

    private record Ids(Long user, Long store, Long template, Long rule, Long summary) {
    }

    private static Ids insertClosedMonthWithPerfectRule(JdbcTemplate db) {
        db.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v13@test.com', '사장', '01000000000', 'ACTIVE', NOW(6), NOW(6))""");
        Long user = lastId(db);
        db.update("INSERT INTO stores (name, status, created_at, updated_at) VALUES ('매장', 'ACTIVE', NOW(6), NOW(6))");
        Long store = lastId(db);
        db.update("""
                INSERT INTO store_members (store_id, user_id, role, status, created_at, updated_at)
                VALUES (?, ?, 'EMPLOYEE', 'ACTIVE', NOW(6), NOW(6))""", store, user);
        Long member = lastId(db);
        db.update("""
                INSERT INTO attendance_closings (store_id, period_start, period_end, closed_by, closed_at, created_at, updated_at)
                VALUES (?, '2030-01-01', '2030-01-31', ?, NOW(6), NOW(6), NOW(6))""", store, user);
        Long closing = lastId(db);
        db.update("""
                INSERT INTO attendance_closing_summaries (closing_id, store_member_id, member_status, schedule_count,
                    work_day_count, work_minutes, late_count, early_leave_count, absent_count, missing_clock_out_count,
                    unscheduled_count, created_at, updated_at)
                VALUES (?, ?, 'ACTIVE', 3, 3, 1440, 0, 0, 0, 0, 0, NOW(6), NOW(6))""", closing, member);
        Long summary = lastId(db);
        db.update("""
                INSERT INTO coupon_templates (store_id, name, valid_days, active, created_by, created_at, updated_at)
                VALUES (?, '음료', 7, TRUE, ?, NOW(6), NOW(6))""", store, user);
        Long template = lastId(db);
        Ids ids = new Ids(user, store, template, null, summary);
        insertRule(db, ids, "PERFECT_ATTENDANCE", 3, null, null);
        return new Ids(user, store, template, lastId(db), summary);
    }

    // V12 시점에는 min_cover_count 컬럼이 없으므로 null이면 컬럼을 빼고 넣는다
    private static void insertRule(JdbcTemplate db, Ids ids, String type, Integer minSchedules, Integer minMinutes,
                                   Integer minCovers) {
        String coverColumn = minCovers == null ? "" : ", min_cover_count";
        String coverValue = minCovers == null ? "" : ", " + minCovers;
        db.update("INSERT INTO reward_rules (store_id, type, name, min_schedule_count, min_work_minutes" + coverColumn
                + ", coupon_template_id, quantity, active, created_by, created_at, updated_at)"
                + " VALUES (?, ?, '규칙', ?, ?" + coverValue + ", ?, 1, TRUE, ?, NOW(6), NOW(6))",
                ids.store(), type, minSchedules, minMinutes, ids.template(), ids.user());
    }

    private static Long lastId(JdbcTemplate db) {
        return db.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private static void migrate(SingleConnectionDataSource dataSource, String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").target(target).load().migrate();
    }

    // 테스트용 DB를 만들고 지우려고 root로 접속 (Testcontainers MySQL은 root 비밀번호가 사용자 비밀번호와 같다).
    // LAST_INSERT_ID()는 연결마다 따로라 연결 하나를 계속 쓴다
    private SingleConnectionDataSource dataSource(String database) {
        String url = "jdbc:mysql://" + mysql.getHost() + ":" + mysql.getMappedPort(3306) + "/" + database;
        return new SingleConnectionDataSource(url, "root", mysql.getPassword(), true);
    }
}
