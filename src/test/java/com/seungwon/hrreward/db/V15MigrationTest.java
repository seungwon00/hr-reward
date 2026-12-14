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
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// V15 (임금명세서): 지급일 기본값·CHECK, 명세서 금액 정합성 CHECK, 마감 × 직원 유니크, 계산 방법 줄 모양
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V15MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long storeId;
    private Long memberId;
    private Long closingId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v15@test.com', '사장', '01000000000', 'ACTIVE', NOW(6), NOW(6))
                """);
        Long userId = lastId();
        jdbcTemplate.update("INSERT INTO stores (name, status, created_at, updated_at) VALUES ('매장', 'ACTIVE', NOW(6), NOW(6))");
        storeId = lastId();
        jdbcTemplate.update("""
                INSERT INTO store_members (store_id, user_id, role, status, created_at, updated_at)
                VALUES (?, ?, 'OWNER', 'ACTIVE', NOW(6), NOW(6))
                """, storeId, userId);
        memberId = lastId();
        jdbcTemplate.update("""
                INSERT INTO attendance_closings (store_id, period_start, period_end, closed_by, closed_at,
                                                 created_at, updated_at)
                VALUES (?, '2026-11-01', '2026-11-30', ?, NOW(6), NOW(6), NOW(6))
                """, storeId, userId);
        closingId = lastId();
    }

    @Test
    void payDayDefaultsToNextMonthTenthAndIsChecked() {
        jdbcTemplate.update("""
                INSERT INTO store_pay_settings (store_id, payroll_visible_to_employees, created_at, updated_at)
                VALUES (?, TRUE, NOW(6), NOW(6))
                """, storeId);

        assertThat(jdbcTemplate.queryForMap("SELECT pay_day, pay_month_offset FROM store_pay_settings WHERE store_id = ?",
                storeId)).containsEntry("pay_day", 10).containsEntry("pay_month_offset", 1);
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE store_pay_settings SET pay_day = 32 WHERE store_id = ?", storeId))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE store_pay_settings SET pay_month_offset = 2 WHERE store_id = ?", storeId))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void statementAmountsMustAddUp() {
        // 기본급 41,280 + 야간 10,320 = 51,600, 3.3% 1,540 + 150 = 1,690 → 49,910
        assertThatCode(() -> insertStatement(51_600, 1_540, 150, 1_690, 49_910)).doesNotThrowAnyException();
        // 같은 마감의 같은 직원은 한 건
        assertThatThrownBy(() -> insertStatement(51_600, 1_540, 150, 1_690, 49_910))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void inconsistentAmountsAreRejected() {
        assertThatThrownBy(() -> insertStatement(51_000, 1_540, 150, 1_690, 49_310))
                .as("지급 총액 ≠ 항목 합").isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertStatement(51_600, 1_540, 150, 1_600, 50_000))
                .as("공제 총액 ≠ 공제 합").isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertStatement(51_600, 1_540, 150, 1_690, 50_000))
                .as("실지급 ≠ 총액 - 공제").isInstanceOf(DataAccessException.class);
    }

    @Test
    void lineIsEitherPayOrDeduction() {
        insertStatement(51_600, 1_540, 150, 1_690, 49_910);
        Long statementId = lastId();

        assertThatCode(() -> jdbcTemplate.update("""
                INSERT INTO payroll_statement_lines (statement_id, line_order, item, minutes, hourly_wage, multiplier,
                                                     amount, note)
                VALUES (?, 1, 'NIGHT', 120, 10320, 0.50, 10320, '2시간 × 10,320원 × 0.5')
                """, statementId)).doesNotThrowAnyException();
        assertThatCode(() -> jdbcTemplate.update("""
                INSERT INTO payroll_statement_lines (statement_id, line_order, item, base_amount, rate, amount, note)
                VALUES (?, 2, 'INCOME_TAX', 51600, 0.03000, 1540, '지급 총액 × 3%')
                """, statementId)).doesNotThrowAnyException();
        // 시간 수 없는 지급 줄, 같은 순서 번호는 거부
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO payroll_statement_lines (statement_id, line_order, item, amount, note)
                VALUES (?, 3, 'BASE', 41280, '기본급')
                """, statementId)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO payroll_statement_lines (statement_id, line_order, item, minutes, hourly_wage, multiplier,
                                                     amount, note)
                VALUES (?, 1, 'BASE', 240, 10320, 1.00, 41280, '4시간 × 10,320원')
                """, statementId)).isInstanceOf(DataAccessException.class);
    }

    private void insertStatement(long gross, long incomeTax, long localTax, long totalDeduction, long net) {
        jdbcTemplate.update("""
                INSERT INTO payroll_statements (store_id, closing_id, store_member_id, member_name, period_start,
                    period_end, pay_date, issued_at, workforce_size, deduction_type, work_minutes, estimated_minutes,
                    overtime_minutes, night_minutes, holiday_minutes, holiday_over8_minutes, weekly_holiday_minutes,
                    base_pay, weekly_holiday_pay, overtime_pay, night_pay, holiday_pay, gross_pay, income_tax,
                    local_income_tax, national_pension, health_insurance, long_term_care, employment_insurance,
                    total_deduction, net_pay, insurance_rates_provisional, excluded_items, created_at, updated_at)
                VALUES (?, ?, ?, '직원', '2026-11-01', '2026-11-30', '2026-12-10', NOW(6), 'FIVE_OR_MORE',
                    'BUSINESS_INCOME', 240, 0, 0, 120, 0, 0, 0, 41280, 0, 0, 10320, 0, ?, ?, ?, 0, 0, 0, 0, ?, ?,
                    FALSE, '', NOW(6), NOW(6))
                """, storeId, closingId, memberId, gross, incomeTax, localTax, totalDeduction, net);
    }

    private Long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
