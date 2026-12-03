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
class V6MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long userId;
    private Long storeId;
    private Long memberId;
    private Long templateId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v6@test.com', '직원', '01000000000', 'ACTIVE', NOW(6), NOW(6))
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
    }

    @Test
    void templateValidDaysAreLimited() {
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE coupon_templates SET valid_days = 0 WHERE id = ?", templateId))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE coupon_templates SET valid_days = 366 WHERE id = ?", templateId))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void codeIsUnique() {
        insertCoupon("ABCDE23456", "MANUAL", "칭찬");

        assertThatThrownBy(() -> insertCoupon("ABCDE23456", "MANUAL", "칭찬")).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void manualCouponNeedsReason() {
        assertThatThrownBy(() -> insertCoupon("ABCDE23456", "MANUAL", null)).isInstanceOf(DataAccessException.class);
        assertThatCode(() -> insertCoupon("ABCDE23457", "RULE", null)).doesNotThrowAnyException();
    }

    @Test
    void usageAndCancellationColumnsFollowStatus() {
        insertCoupon("ABCDE23456", "MANUAL", "칭찬");
        Long couponId = lastId();

        // USED인데 사용 정보 없음, 사용 정보는 있는데 ISSUED
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE coupons SET status = 'USED' WHERE id = ?", couponId))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE coupons SET used_at = NOW(6), used_by = ? WHERE id = ?", userId, couponId))
                .isInstanceOf(DataAccessException.class);
        // 취소 사유 없는 취소
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE coupons SET status = 'CANCELLED', cancelled_at = NOW(6) WHERE id = ?", couponId))
                .isInstanceOf(DataAccessException.class);
        // 시스템 취소(취소자 없음)는 허용
        assertThatCode(() -> jdbcTemplate.update(
                "UPDATE coupons SET status = 'CANCELLED', cancelled_at = NOW(6), cancel_reason = '퇴사' WHERE id = ?", couponId))
                .doesNotThrowAnyException();
    }

    @Test
    void expiryMustBeAfterIssue() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO coupons (store_id, template_id, store_member_id, code, name, source, reason, status,
                                     issued_by, issued_at, expires_at, created_at, updated_at)
                VALUES (?, ?, ?, 'ABCDE23456', '음료 1잔 무료', 'MANUAL', '칭찬', 'ISSUED', ?,
                        '2030-12-03 10:00:00', '2030-12-03 10:00:00', NOW(6), NOW(6))
                """, storeId, templateId, memberId, userId)).isInstanceOf(DataAccessException.class);
    }

    private void insertCoupon(String code, String source, String reason) {
        jdbcTemplate.update("""
                INSERT INTO coupons (store_id, template_id, store_member_id, code, name, source, reason, status,
                                     issued_by, issued_at, expires_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, '음료 1잔 무료', ?, ?, 'ISSUED', ?,
                        '2030-12-03 10:00:00', '2030-12-10 00:00:00', NOW(6), NOW(6))
                """, storeId, templateId, memberId, code, source, reason, userId);
    }

    private Long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
