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
class V8MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long userId;
    private Long storeId;
    private Long memberId;
    private Long templateId;
    private Long closingId;
    private Long summaryId;
    private Long ruleId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v8@test.com', '직원', '01000000000', 'ACTIVE', NOW(6), NOW(6))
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
                INSERT INTO coupon_templates (store_id, name, valid_days, active, created_by, created_at, updated_at)
                VALUES (?, '음료 1잔 무료', 7, TRUE, ?, NOW(6), NOW(6))
                """, storeId, userId);
        templateId = lastId();
        jdbcTemplate.update("""
                INSERT INTO attendance_closings (store_id, period_start, period_end, closed_by, closed_at, created_at, updated_at)
                VALUES (?, '2030-01-01', '2030-01-31', ?, NOW(6), NOW(6), NOW(6))
                """, storeId, userId);
        closingId = lastId();
        jdbcTemplate.update("""
                INSERT INTO attendance_closing_summaries
                    (closing_id, store_member_id, member_status, schedule_count, work_day_count, work_minutes,
                     late_count, early_leave_count, absent_count, missing_clock_out_count, unscheduled_count,
                     created_at, updated_at)
                VALUES (?, ?, 'ACTIVE', 12, 12, 5760, 0, 0, 0, 0, 0, NOW(6), NOW(6))
                """, closingId, memberId);
        summaryId = lastId();
        insertRule("PERFECT_ATTENDANCE", 12, null);
        ruleId = lastId();
    }

    @Test
    void ruleParametersMatchType() {
        assertThatCode(() -> insertRule("WORK_HOURS", null, 4800)).doesNotThrowAnyException();
        assertThatCode(() -> insertRule("PERFECT_ATTENDANCE", 100, null)).doesNotThrowAnyException();
        assertThatThrownBy(() -> insertRule("PERFECT_ATTENDANCE", 101, null)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertRule("PERFECT_ATTENDANCE", 0, null)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertRule("PERFECT_ATTENDANCE", null, null)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertRule("PERFECT_ATTENDANCE", 12, 4800)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertRule("WORK_HOURS", 12, null)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertRule("UNKNOWN", 12, null)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void oneCandidatePerClosingRuleAndMember() {
        insertCandidate("PENDING", null);

        assertThatThrownBy(() -> insertCandidate("PENDING", null)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void approvalNeedsDecider() {
        assertThatThrownBy(() -> insertCandidate("APPROVED", null)).isInstanceOf(DataAccessException.class);
        assertThatCode(() -> insertCandidate("APPROVED", userId)).doesNotThrowAnyException();
    }

    @Test
    void ruleCouponsLinkTheirSource() {
        insertCandidate("APPROVED", userId);
        Long candidateId = lastId();

        // RULE인데 출처 없음 / MANUAL인데 출처 있음 / 출처 일부만
        assertThatThrownBy(() -> insertCoupon("ABCDE23456", "RULE", null, null, null)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertCoupon("ABCDE23457", "MANUAL", closingId, ruleId, candidateId)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertCoupon("ABCDE23458", "RULE", null, ruleId, candidateId)).isInstanceOf(DataAccessException.class);
        assertThatCode(() -> insertCoupon("ABCDE23459", "RULE", closingId, ruleId, candidateId)).doesNotThrowAnyException();
        assertThatCode(() -> insertCoupon("ABCDE2345A", "MANUAL", null, null, null)).doesNotThrowAnyException();
    }

    private void insertRule(String type, Integer minSchedules, Integer minMinutes) {
        jdbcTemplate.update("""
                INSERT INTO reward_rules (store_id, type, name, min_schedule_count, min_work_minutes, coupon_template_id,
                                          quantity, active, created_by, created_at, updated_at)
                VALUES (?, ?, '개근 보상', ?, ?, ?, 1, TRUE, ?, NOW(6), NOW(6))
                """, storeId, type, minSchedules, minMinutes, templateId, userId);
    }

    private void insertCandidate(String status, Long decidedBy) {
        jdbcTemplate.update("""
                INSERT INTO reward_candidates (store_id, closing_id, reward_rule_id, store_member_id, summary_id, status,
                                               rule_type, rule_name, min_schedule_count, coupon_template_id, coupon_name,
                                               coupon_valid_days, quantity, decided_by, decided_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'PERFECT_ATTENDANCE', '개근 보상', 12, ?, '음료 1잔 무료', 7, 1, ?,
                        IF(? IS NULL, NULL, NOW(6)), NOW(6), NOW(6))
                """, storeId, closingId, ruleId, memberId, summaryId, status, templateId, decidedBy, decidedBy);
    }

    private void insertCoupon(String code, String source, Long closing, Long rule, Long candidate) {
        jdbcTemplate.update("""
                INSERT INTO coupons (store_id, template_id, store_member_id, code, name, source, status, issued_by,
                                     issued_at, expires_at, closing_id, reward_rule_id, reward_candidate_id,
                                     created_at, updated_at)
                VALUES (?, ?, ?, ?, '음료 1잔 무료', ?, 'ISSUED', ?, '2030-02-01 10:00:00', '2030-02-08 00:00:00',
                        ?, ?, ?, NOW(6), NOW(6))
                """, storeId, templateId, memberId, code, source, userId, closing, rule, candidate);
    }

    private Long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
