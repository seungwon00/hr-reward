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

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// V14 (예상 급여 설정): 플랫폼 표 시드, 시급 이력 유니크(매장 기본 포함)·CHECK
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class V14MigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long userId;
    private Long storeId;
    private Long memberId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO users (email, name, phone, status, created_at, updated_at)
                VALUES ('v14@test.com', '사장', '01000000000', 'ACTIVE', NOW(6), NOW(6))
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
    void seedsPlatformTables() {
        assertThat(jdbcTemplate.queryForObject("SELECT hourly_wage FROM minimum_wages WHERE year = 2026", BigDecimal.class))
                .isEqualByComparingTo("10320");
        assertThat(jdbcTemplate.queryForObject("SELECT hourly_wage FROM minimum_wages WHERE year = 2027", BigDecimal.class))
                .isEqualByComparingTo("10700");
        // 2026 법 개정: 노동절·제헌절이 관공서 공휴일
        assertThat(jdbcTemplate.queryForList(
                "SELECT name FROM public_holidays WHERE holiday_date IN ('2026-05-01', '2026-07-17') ORDER BY holiday_date",
                String.class)).containsExactly("노동절", "제헌절");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT kind FROM public_holidays WHERE holiday_date = '2026-06-03'", String.class)).isEqualTo("ELECTION");
        // 2027 대체공휴일 7일 (한국천문연구원 2027 월력요항)
        assertThat(jdbcTemplate.queryForList(
                "SELECT holiday_date FROM public_holidays WHERE kind = 'SUBSTITUTE' AND YEAR(holiday_date) = 2027 ORDER BY 1",
                String.class)).containsExactly("2027-02-09", "2027-05-03", "2027-07-19", "2027-08-16", "2027-10-04",
                "2027-10-11", "2027-12-27");
        // 확인 필요로 남은 날짜가 없고, 모든 행에 출처가 있다
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM public_holidays WHERE source_note LIKE '%확인 필요%'", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT source_note FROM public_holidays WHERE holiday_date = '2027-07-19'", String.class))
                .isEqualTo("한국천문연구원 2027 월력요항(astro.kasi.re.kr)");
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO public_holidays VALUES ('2028-01-01', '신정', 'PUBLIC', '테스트')"))
                .isInstanceOf(DataAccessException.class);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT provisional FROM social_insurance_rates WHERE year = 2027", Boolean.class)).isTrue();
    }

    @Test
    void oneWageRowPerTargetAndDateIncludingStoreDefault() {
        insertWage(null, "10320", "2026-01-01");
        // 매장 기본(store_member_id NULL)도 같은 날 두 번은 안 된다
        assertThatThrownBy(() -> insertWage(null, "11000", "2026-01-01")).isInstanceOf(DataAccessException.class);

        insertWage(memberId, "12000", "2026-01-01");
        assertThatThrownBy(() -> insertWage(memberId, null, "2026-01-01")).isInstanceOf(DataAccessException.class);
        assertThatCode(() -> insertWage(memberId, null, "2026-02-01")).doesNotThrowAnyException();
    }

    @Test
    void storeDefaultNeedsWageAndWageInRange() {
        assertThatThrownBy(() -> insertWage(null, null, "2026-01-01")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertWage(memberId, "0", "2026-01-01")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertWage(memberId, "1000001", "2026-01-01")).isInstanceOf(DataAccessException.class);
    }

    @Test
    void payProfileWeeklyHolidayMustBeDayOfWeek() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO store_member_pay_profiles (store_member_id, deduction_type, weekly_holiday, created_at, updated_at)
                VALUES (?, 'NONE', 'SUN', NOW(6), NOW(6))
                """, memberId)).isInstanceOf(DataAccessException.class);
        assertThatCode(() -> jdbcTemplate.update("""
                INSERT INTO store_member_pay_profiles (store_member_id, deduction_type, weekly_holiday, created_at, updated_at)
                VALUES (?, 'NONE', 'SUNDAY', NOW(6), NOW(6))
                """, memberId)).doesNotThrowAnyException();
    }

    private void insertWage(Long member, String wage, String effectiveFrom) {
        jdbcTemplate.update("""
                INSERT INTO hourly_wages (store_id, store_member_id, hourly_wage, effective_from, created_by,
                                          created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, NOW(6), NOW(6))
                """, storeId, member, wage == null ? null : new BigDecimal(wage), effectiveFrom, userId);
    }

    private Long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
