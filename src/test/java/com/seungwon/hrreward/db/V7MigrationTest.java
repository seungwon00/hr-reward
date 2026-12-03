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

// V7: 지급 사유·취소 사유는 선택
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V7MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long userId;
    private Long couponId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v7@test.com', '사장', '01000000000', 'ACTIVE', NOW(6), NOW(6))
                """);
        userId = lastId();
        jdbcTemplate.update("INSERT INTO stores (name, status, created_at, updated_at) VALUES ('매장', 'ACTIVE', NOW(6), NOW(6))");
        Long storeId = lastId();
        jdbcTemplate.update("""
                INSERT INTO store_members (store_id, user_id, role, status, created_at, updated_at)
                VALUES (?, ?, 'EMPLOYEE', 'ACTIVE', NOW(6), NOW(6))
                """, storeId, userId);
        Long memberId = lastId();
        jdbcTemplate.update("""
                INSERT INTO coupon_templates (store_id, name, valid_days, active, created_by, created_at, updated_at)
                VALUES (?, '음료 1잔 무료', 7, TRUE, ?, NOW(6), NOW(6))
                """, storeId, userId);
        Long templateId = lastId();
        // 사유 없는 수동 지급
        jdbcTemplate.update("""
                INSERT INTO coupons (store_id, template_id, store_member_id, code, name, source, reason, status,
                                     issued_by, issued_at, expires_at, created_at, updated_at)
                VALUES (?, ?, ?, 'ABCDE23456', '음료 1잔 무료', 'MANUAL', NULL, 'ISSUED', ?,
                        '2030-12-03 10:00:00', '2030-12-10 00:00:00', NOW(6), NOW(6))
                """, storeId, templateId, memberId, userId);
        couponId = lastId();
    }

    @Test
    void cancelWithoutReasonIsAllowed() {
        assertThatCode(() -> jdbcTemplate.update(
                "UPDATE coupons SET status = 'CANCELLED', cancelled_at = NOW(6), cancelled_by = ? WHERE id = ?",
                userId, couponId)).doesNotThrowAnyException();
    }

    @Test
    void cancellationColumnsStillFollowStatus() {
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE coupons SET cancel_reason = '실수' WHERE id = ?", couponId))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE coupons SET cancelled_by = ? WHERE id = ?", userId, couponId))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE coupons SET status = 'CANCELLED' WHERE id = ?", couponId))
                .isInstanceOf(DataAccessException.class);
    }

    private Long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
