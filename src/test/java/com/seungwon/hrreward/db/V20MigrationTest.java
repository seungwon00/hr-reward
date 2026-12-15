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

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// V20 (학생 포인트·쿠폰 받는 사람·학생 월 마감): 쿠폰은 직원·학생 중 정확히 하나, 적립 멱등 키·취소 1번, 규칙·마감 CHECK
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V20MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long userId;
    private Long storeId;
    private Long memberId;
    private Long studentId;
    private Long templateId;
    private Long ruleId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v20@test.com', '원장', '01000000000', 'ACTIVE', NOW(6), NOW(6))
                """);
        userId = lastId();
        jdbcTemplate.update("""
                INSERT INTO stores (name, type, status, created_at, updated_at)
                VALUES ('학원', 'ACADEMY', 'ACTIVE', NOW(6), NOW(6))
                """);
        storeId = lastId();
        jdbcTemplate.update("""
                INSERT INTO store_members (store_id, user_id, role, status, created_at, updated_at)
                VALUES (?, ?, 'OWNER', 'ACTIVE', NOW(6), NOW(6))
                """, storeId, userId);
        memberId = lastId();
        jdbcTemplate.update("""
                INSERT INTO students (store_id, name, grade, status, pin_hmac, pin_key_version, pin_issued_at,
                                      created_by, created_at, updated_at)
                VALUES (?, '김민준', 'E3', 'ACTIVE', ?, 1, NOW(6), ?, NOW(6), NOW(6))
                """, storeId, "a".repeat(64), userId);
        studentId = lastId();
        jdbcTemplate.update("""
                INSERT INTO coupon_templates (store_id, name, valid_days, active, created_by, created_at, updated_at)
                VALUES (?, '간식', 30, TRUE, ?, NOW(6), NOW(6))
                """, storeId, userId);
        templateId = lastId();
        jdbcTemplate.update("""
                INSERT INTO student_reward_rules (store_id, name, metric, threshold, period, points, active, created_by,
                                                  created_at, updated_at)
                VALUES (?, '간식', 'ATTENDANCE_DAYS', 10, 'MONTH', 100, TRUE, ?, NOW(6), NOW(6))
                """, storeId, userId);
        ruleId = lastId();
    }

    @Test
    void couponHasExactlyOneRecipient() {
        Long ledgerId = insertLedger("SPEND_EXCHANGE", -100, null, null, "EXCHANGE_ITEM", 1L);

        // 둘 다 없음 / 둘 다 있음
        assertThatThrownBy(() -> insertCoupon("C000000001", null, null, "MANUAL", null))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertCoupon("C000000002", memberId, studentId, "MANUAL", null))
                .isInstanceOf(DataAccessException.class);
        assertThatCode(() -> insertCoupon("C000000003", memberId, null, "MANUAL", null)).doesNotThrowAnyException();
        assertThatCode(() -> insertCoupon("C000000004", null, studentId, "EXCHANGE", ledgerId))
                .doesNotThrowAnyException();
    }

    @Test
    void exchangeCouponsGoToStudentsWithTheirLedgerRow() {
        Long ledgerId = insertLedger("SPEND_EXCHANGE", -100, null, null, "EXCHANGE_ITEM", 1L);

        // 교환 쿠폰인데 원장 행이 없음 / 직원에게 교환 쿠폰 / 교환이 아닌데 원장 행
        assertThatThrownBy(() -> insertCoupon("C000000005", null, studentId, "EXCHANGE", null))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertCoupon("C000000006", memberId, null, "EXCHANGE", ledgerId))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertCoupon("C000000007", null, studentId, "MANUAL", ledgerId))
                .isInstanceOf(DataAccessException.class);
        // 원장 행 하나에 쿠폰 하나
        insertCoupon("C000000008", null, studentId, "EXCHANGE", ledgerId);
        assertThatThrownBy(() -> insertCoupon("C000000009", null, studentId, "EXCHANGE", ledgerId))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void sameAwardKeyIsStoredOnce() {
        insertLedger("EARN_RULE", 100, "7:2027-03:1", 1, null, null);

        assertThatThrownBy(() -> insertLedger("EARN_RULE", 100, "7:2027-03:1", 1, null, null))
                .isInstanceOf(DataAccessException.class);
        assertThatCode(() -> insertLedger("EARN_RULE", 100, "7:2027-03:1#2", 1, null, null)).doesNotThrowAnyException();
    }

    @Test
    void aRowIsReversedAtMostOnce() {
        Long earned = insertLedger("EARN_RULE", 100, "7:2027-03:1", 1, null, null);
        insertLedger("REVERSAL", -100, null, null, "LEDGER", earned);

        assertThatThrownBy(() -> insertLedger("REVERSAL", -100, null, null, "LEDGER", earned))
                .isInstanceOf(DataAccessException.class);
        // 취소 행은 원장 행을 가리켜야 한다
        assertThatThrownBy(() -> insertLedger("REVERSAL", -100, null, null, null, null))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void ledgerSignsAndManualMemoAreChecked() {
        assertThatThrownBy(() -> insertLedger("EARN_RULE", -100, "7:2027-03:2", 2, null, null))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertLedger("SPEND_EXCHANGE", 100, null, null, "EXCHANGE_ITEM", 1L))
                .isInstanceOf(DataAccessException.class);
        // 수동 지급은 사유 필수
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO student_point_ledger (store_id, student_id, amount, type, created_by, created_at)
                VALUES (?, ?, 50, 'EARN_MANUAL', ?, NOW(6))
                """, storeId, studentId, userId)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void perfectMonthRuleIsOncePerMonth() {
        String sql = """
                INSERT INTO student_reward_rules (store_id, name, metric, threshold, period, points, active, created_by,
                                                  created_at, updated_at)
                VALUES (?, '개근', 'PERFECT_MONTH', ?, ?, 300, TRUE, ?, NOW(6), NOW(6))
                """;
        assertThatThrownBy(() -> jdbcTemplate.update(sql, storeId, 2, "MONTH", userId))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(sql, storeId, 1, "ALL", userId))
                .isInstanceOf(DataAccessException.class);
        assertThatCode(() -> jdbcTemplate.update(sql, storeId, 1, "MONTH", userId)).doesNotThrowAnyException();
    }

    @Test
    void oneActiveClosingPerMonth() {
        String sql = """
                INSERT INTO student_attendance_closings (store_id, period_start, period_end, closed_by, closed_at,
                                                         cancelled_by, cancelled_at, created_at, updated_at)
                VALUES (?, '2027-03-01', '2027-03-31', ?, NOW(6), ?, ?, NOW(6), NOW(6))
                """;
        jdbcTemplate.update(sql, storeId, userId, userId, "2027-04-02 10:00:00");
        jdbcTemplate.update(sql, storeId, userId, null, null);

        assertThatThrownBy(() -> jdbcTemplate.update(sql, storeId, userId, null, null))
                .isInstanceOf(DataAccessException.class);
    }

    private Long insertLedger(String type, int amount, String awardKey, Integer seq, String refType, Long refId) {
        jdbcTemplate.update("""
                INSERT INTO student_point_ledger (store_id, student_id, amount, type, rule_id, period_key, award_seq,
                                                  award_key, ref_type, ref_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(6))
                """, storeId, studentId, amount, type, awardKey == null ? null : ruleId,
                awardKey == null ? null : "2027-03", seq, awardKey, refType, refId);
        return lastId();
    }

    private void insertCoupon(String code, Long member, Long student, String source, Long ledgerId) {
        jdbcTemplate.update("""
                INSERT INTO coupons (store_id, template_id, store_member_id, student_id, code, name, source, status,
                                     issued_by, issued_at, expires_at, ledger_id, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, '간식', ?, 'ISSUED', ?, '2027-03-02 10:00:00', '2027-04-01 00:00:00', ?,
                        NOW(6), NOW(6))
                """, storeId, templateId, member, student, code, source, userId, ledgerId);
    }

    private Long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
