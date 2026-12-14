package com.seungwon.hrreward.payroll.domain;

import com.seungwon.hrreward.payroll.domain.ScheduledShift.Attendance;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 급여 계산 엔진. 숫자는 설계 docs/design/payroll.md 3·4장 예시와 1:1로 맞춘다.
 * 기본 조건: 2026년 12월, 시급 10,320원(2027-01-01부터 10,700원), 5인 이상, 공제 없음
 */
class PayrollCalculatorTest {

    static final YearMonth DEC = YearMonth.of(2026, 12);
    static final YearMonth JAN = YearMonth.of(2027, 1);
    static final LocalDate XMAS = LocalDate.of(2026, 12, 25); // 금, 관공서 공휴일
    static final LocalDate NEW_YEAR = LocalDate.of(2027, 1, 1); // 금, 관공서 공휴일
    static final MinimumWageTable MINIMUM = new MinimumWageTable(Map.of(2026, bd(10_320), 2027, bd(10_700)));
    static final WageTable WAGES = new WageTable(List.of(
            new WageTable.Entry(LocalDate.of(2020, 1, 1), bd(10_320)),
            new WageTable.Entry(LocalDate.of(2027, 1, 1), bd(10_700))), List.of());
    static final SocialInsuranceRates RATES_2026 = new SocialInsuranceRates(
            new BigDecimal("0.04750"), new BigDecimal("0.03595"), new BigDecimal("0.13140"), new BigDecimal("0.00900"));
    static final SocialInsuranceRates RATES_2027 = new SocialInsuranceRates(
            new BigDecimal("0.05000"), new BigDecimal("0.03595"), new BigDecimal("0.13900"), new BigDecimal("0.01000"));

    // ---------- 기본급 ----------

    @Nested
    @DisplayName("기본급 = 일한 분 × 시급 ÷ 60 (근로기준법 제2조 제1항 제5호, 최저임금법 제6조)")
    class Base {

        @Test
        @DisplayName("설계 3.1: 실근무 87시간 30분(5,250분) × 10,320원 = 903,000원")
        void designExample() {
            Input in = input().workforce(WorkforceSize.UNDER_FIVE);
            for (int day = 1; day <= 21; day++) {
                in.worked(shift(LocalDate.of(2026, 12, day), "09:00", "13:10", 0)); // 250분 × 21일
            }
            PayrollResult r = in.calculate();

            assertThat(r.workMinutes()).isEqualTo(5_250);
            assertWon(r.amounts().base(), 903_000);
        }

        @Test
        @DisplayName("반올림: 줄 합계에서 원 미만 HALF_UP (10,321원 × 50분 = 8,600.83 → 8,601, 10,323원 × 10분 = 1,720.5 → 1,721)")
        void roundsHalfUpOncePerLine() {
            assertWon(input().wages(WageTable.storeDefault(LocalDate.of(2020, 1, 1), 10_321))
                    .worked(shift(day(7), "09:00", "09:50", 0)).calculate().amounts().base(), 8_601);
            assertWon(input().wages(WageTable.storeDefault(LocalDate.of(2020, 1, 1), 10_323))
                    .worked(shift(day(7), "09:00", "09:10", 0)).calculate().amounts().base(), 1_721);
        }

        @Test
        @DisplayName("월 중 시급 변경: 적용일 0시에서 나눠 줄을 시급별로 (12/15 22:00~12/16 02:00, 12/16부터 11,000원)")
        void wageChangeMidMonthSplitsAtMidnight() {
            WageTable wages = new WageTable(List.of(
                    new WageTable.Entry(LocalDate.of(2020, 1, 1), bd(10_320)),
                    new WageTable.Entry(day(16), bd(11_000))), List.of());
            PayrollResult r = input().workforce(WorkforceSize.UNDER_FIVE).wages(wages)
                    .worked(overnight(day(15), "22:00", "02:00", 0)).calculate();

            assertThat(lines(r, PayItem.BASE)).extracting(PayrollLine::hourlyWage, PayrollLine::amount)
                    .containsExactly(
                            org.assertj.core.groups.Tuple.tuple(bd(10_320), bd(20_640)), // 120분
                            org.assertj.core.groups.Tuple.tuple(bd(11_000), bd(22_000))); // 120분
            assertWon(r.amounts().base(), 42_640);
        }

        @Test
        @DisplayName("시급이 없는 날의 근무가 있으면 금액을 계산하지 않고 WAGE_NOT_SET")
        void missingWage() {
            PayrollResult r = input().wages(new WageTable(List.of(), List.of()))
                    .worked(shift(day(7), "09:00", "13:00", 0)).calculate();

            assertThat(r.amounts()).isNull();
            assertThat(r.workMinutes()).isEqualTo(240);
            assertThat(r.warnings()).contains(PayrollWarning.WAGE_NOT_SET);
        }

        @Test
        @DisplayName("최저임금 미달 경고는 그 분의 연도 기준 (최저임금법 제6조, 제10조 1월 1일 효력)")
        void minimumWageByYearOfTheMinute() {
            WorkedShift yearEnd = overnight(day(31), "22:00", "03:00", 30);
            // 2027년에도 10,320원이면 2027분이 10,700원 미만
            PayrollResult flat = input().wages(WageTable.storeDefault(LocalDate.of(2020, 1, 1), 10_320))
                    .worked(yearEnd).calculate();
            PayrollResult raised = input().worked(yearEnd).calculate();

            assertThat(flat.warnings()).contains(PayrollWarning.BELOW_MINIMUM_WAGE);
            assertThat(raised.warnings()).doesNotContain(PayrollWarning.BELOW_MINIMUM_WAGE);
        }
    }

    // ---------- 주휴 ----------

    @Nested
    @DisplayName("주휴수당 (근로기준법 제55조 제1항, 시행령 제30조 제1항, 제18조 제3항): min(주 소정, 40h) ÷ 40 × 8h × 일요일 시급")
    class WeeklyHoliday {

        // 12/7(월) ~ 12/13(일) 주
        @ParameterizedTest(name = "주 소정 {0}분 ({1}) → {2}원")
        @CsvSource({
                "1200, '월~금 4시간', 41280",   // 20 ÷ 40 × 8 = 4시간
                "900,  '15시간 정확히(포함)', 30960", // 3시간
                "899,  '14시간 59분(제외)', 0",
                "870,  '14시간 30분', 0",
                "2640, '44시간 → 40시간 상한', 82560", // 8시간
        })
        void designTable(long weeklyMinutes, String label, long expected) {
            Input in = input().workforce(WorkforceSize.UNDER_FIVE);
            spread(in, 7, weeklyMinutes, Attendance.ATTENDED);
            PayrollResult r = in.calculate();

            assertWon(r.amounts().weeklyHoliday(), expected);
        }

        @Test
        @DisplayName("결근 1건이면 개근 아님 → 0원 (시행령 제30조 제1항)")
        void absentBreaksPerfectAttendance() {
            Input in = input();
            for (int d = 7; d <= 11; d++) {
                in.scheduled(new ScheduledShift(day(d), 240, d == 9 ? Attendance.ABSENT : Attendance.ATTENDED));
            }
            assertWon(in.calculate().amounts().weeklyHoliday(), 0);
        }

        @Test
        @DisplayName("지각·조퇴는 결근이 아니므로 개근 유지 (입력에서 출근 ATTENDED로 온다, 확인 필요 해석)")
        void lateIsStillAttended() {
            Input in = input();
            spread(in, 7, 1200, Attendance.ATTENDED);
            assertWon(in.calculate().amounts().weeklyHoliday(), 41_280);
        }

        @Test
        @DisplayName("대타로 넘긴 근무는 소정근로일에서 빠짐: 4일 × 4시간 = 16시간 → 3.2시간 → 33,024원")
        void givenAwayShiftLeavesTheWeek() {
            Input in = input();
            for (int d = 7; d <= 10; d++) {
                in.scheduled(new ScheduledShift(day(d), 240, Attendance.ATTENDED));
            }
            PayrollResult r = in.calculate();

            assertWon(r.amounts().weeklyHoliday(), 33_024);
            assertThat(r.weeklyHolidayMinutes()).isEqualByComparingTo("192"); // 3시간 12분
        }

        @Test
        @DisplayName("아직 지나지 않은 근무가 있으면 개근 예정으로 넣고 WEEKLY_HOLIDAY_PENDING")
        void upcomingCountsAsExpected() {
            Input in = input();
            spread(in, 7, 1200, Attendance.UPCOMING);
            PayrollResult r = in.calculate();

            assertWon(r.amounts().weeklyHoliday(), 41_280);
            assertThat(r.warnings()).contains(PayrollWarning.WEEKLY_HOLIDAY_PENDING);
        }

        @Test
        @DisplayName("퇴사 주: 그 주 일요일까지 재직해야 지급 (확인 필요: 2021 고용노동부 행정해석)")
        void leftBeforeSunday() {
            Input leftSaturday = input().employedUntil(day(12));
            spread(leftSaturday, 7, 1200, Attendance.ATTENDED);
            Input leftSunday = input().employedUntil(day(13));
            spread(leftSunday, 7, 1200, Attendance.ATTENDED);

            assertWon(leftSaturday.calculate().amounts().weeklyHoliday(), 0);
            assertWon(leftSunday.calculate().amounts().weeklyHoliday(), 41_280);
        }

        @Test
        @DisplayName("주가 월을 걸치면 일요일이 속한 달에, 일요일 시급으로 (12/28~1/3 → 1월, 10,700원 × 4시간)")
        void weekCrossingMonthGoesToSundaysMonth() {
            Input dec = input();
            Input jan = input().month(JAN);
            for (Input in : List.of(dec, jan)) {
                for (int i = 0; i < 5; i++) {
                    in.scheduled(new ScheduledShift(day(28).plusDays(i), 240, Attendance.ATTENDED)); // 12/28~1/1
                }
            }

            assertWon(dec.calculate().amounts().weeklyHoliday(), 0);
            assertWon(jan.calculate().amounts().weeklyHoliday(), 42_800);
        }

        @Test
        @DisplayName("지난달에 시작한 주(11/30~12/6)는 일요일이 12월이라 12월에 들어간다")
        void weekStartingLastMonthEndsThisMonth() {
            Input in = input();
            for (int i = 0; i < 5; i++) {
                in.scheduled(new ScheduledShift(LocalDate.of(2026, 11, 30).plusDays(i), 240, Attendance.ATTENDED));
            }
            assertWon(in.calculate().amounts().weeklyHoliday(), 41_280);
        }

        @Test
        @DisplayName("5인 미만에도 주휴는 같다 (시행령 제7조 별표1: 제55조 제1항 적용)")
        void appliesUnderFive() {
            Input under = input().workforce(WorkforceSize.UNDER_FIVE);
            spread(under, 7, 1200, Attendance.ATTENDED);
            Input over = input();
            spread(over, 7, 1200, Attendance.ATTENDED);

            assertThat(under.calculate().amounts().weeklyHoliday())
                    .isEqualByComparingTo(over.calculate().amounts().weeklyHoliday());
        }
    }

    // ---------- 연장 ----------

    @Nested
    @DisplayName("연장근로 가산 50% (근로기준법 제50조 1일 8시간·1주 40시간, 제56조 제1항), 5인 이상만")
    class Overtime {

        @Test
        @DisplayName("설계 3.3 ①: 09:00~19:00 휴게 1시간 → 1일 연장 1시간 → 5,160원")
        void daily() {
            PayrollResult r = input().worked(shift(day(7), "09:00", "19:00", 60)).calculate();

            assertThat(r.overtimeMinutes()).isEqualTo(60);
            assertWon(r.amounts().overtime(), 5_160);
            assertWon(r.amounts().base(), 92_880);
        }

        @Test
        @DisplayName("설계 3.3 ②: 월~토 7시간 = 42시간 → 토요일 마지막 2시간이 주 40시간 초과 → 10,320원")
        void weekly() {
            Input in = input();
            for (int d = 7; d <= 12; d++) {
                in.worked(shift(day(d), "09:00", "16:00", 0));
            }
            PayrollResult r = in.calculate();

            assertThat(r.overtimeMinutes()).isEqualTo(120);
            assertWon(r.amounts().overtime(), 10_320);
        }

        @Test
        @DisplayName("설계 3.3 ③: 월~금 9시간 = 45시간 → 1일 연장 5시간, 주 초과 0 (같은 시간을 두 번 세지 않음)")
        void dailyNotCountedTwice() {
            Input in = input();
            for (int d = 7; d <= 11; d++) {
                in.worked(shift(day(d), "09:00", "18:00", 0));
            }
            PayrollResult r = in.calculate();

            assertThat(r.overtimeMinutes()).isEqualTo(300);
            assertWon(r.amounts().overtime(), 25_800);
        }

        @Test
        @DisplayName("설계 3.3 ④: 월~금 8.5시간 + 토 6시간 = 48.5시간 → 연장 8.5시간 → 43,860원")
        void dailyAndWeeklyTogether() {
            Input in = input();
            for (int d = 7; d <= 11; d++) {
                in.worked(shift(day(d), "09:00", "17:30", 0));
            }
            in.worked(shift(day(12), "09:00", "15:00", 0));
            PayrollResult r = in.calculate();

            assertThat(r.overtimeMinutes()).isEqualTo(510);
            assertWon(r.amounts().overtime(), 43_860);
        }

        @Test
        @DisplayName("분할 근무: 같은 날 두 근무를 합쳐 8시간 초과 (09~13, 14~19 → 9시간, 연장 1시간)")
        void splitShiftsShareTheDay() {
            PayrollResult r = input()
                    .worked(shift(day(7), "09:00", "13:00", 0))
                    .worked(shift(day(7), "14:00", "19:00", 0))
                    .calculate();

            assertThat(r.overtimeMinutes()).isEqualTo(60);
        }

        @Test
        @DisplayName("자정 넘는 근무의 하루는 시작일 기준 (12/7 20:00~12/8 06:00 → 10시간, 연장 2시간)")
        void overnightBelongsToStartDay() {
            PayrollResult r = input().worked(overnight(day(7), "20:00", "06:00", 0)).calculate();

            assertThat(r.overtimeMinutes()).isEqualTo(120);
            assertThat(r.nightMinutes()).isEqualTo(480);
        }

        @Test
        @DisplayName("판정은 지나간 시간만 본다: 다음 달 근무를 더해도 이번 달 연장이 바뀌지 않는다")
        void laterDaysDoNotChangeEarlierJudgement() {
            Input decOnly = input();
            Input withJanuary = input();
            for (Input in : List.of(decOnly, withJanuary)) {
                for (int d = 28; d <= 31; d++) {
                    in.worked(shift(day(d), "09:00", "19:00", 0)); // 10시간 × 4일
                }
            }
            withJanuary.worked(shift(LocalDate.of(2027, 1, 2), "09:00", "19:00", 0));

            assertThat(withJanuary.calculate().overtimeMinutes()).isEqualTo(decOnly.calculate().overtimeMinutes()).isEqualTo(480);
        }

        @Test
        @DisplayName("주 52시간 초과는 계산은 그대로 하고 OVER_52_HOURS 경고 (제53조 제1항)")
        void over52HoursWarns() {
            Input in = input();
            for (int d = 7; d <= 12; d++) {
                in.worked(shift(day(d), "09:00", "18:00", 0)); // 9시간 × 6일 = 54시간
            }
            assertThat(in.calculate().warnings()).contains(PayrollWarning.OVER_52_HOURS);
        }
    }

    // ---------- 야간 ----------

    @Nested
    @DisplayName("야간근로 가산 50% (근로기준법 제56조 제3항, 22시~06시), 5인 이상만")
    class Night {

        @Test
        @DisplayName("설계 3.4: 18:00~02:00 휴게 30분 → 휴게는 가산 없는 21:30~22:00에 쉰 것으로 봄(결정 3) → 야간 240분 → 20,640원")
        void designExample() {
            PayrollResult r = input().worked(overnight(day(7), "18:00", "02:00", 30)).calculate();

            assertThat(r.workMinutes()).isEqualTo(450);
            assertThat(r.nightMinutes()).isEqualTo(240);
            assertWon(r.amounts().night(), 20_640);
            assertThat(r.overtimeMinutes()).isZero();
        }

        @Test
        @DisplayName("휴게 배치: 가산 없는 시간이 없으면 가산이 적게 붙는 시간부터 (공휴일 18:00~24:00 휴게 30분 → 휴일만인 18~22시에 쉼, 야간+휴일 2시간은 그대로)")
        void breakGoesToFewerPremiums() {
            Input in = input();
            for (int d = 21; d <= 23; d++) {
                in.scheduled(new ScheduledShift(day(d), 300, Attendance.ATTENDED));
            }
            PayrollResult r = in.worked(overnight(XMAS, "18:00", "00:00", 30)).calculate();

            assertThat(r.nightMinutes()).isEqualTo(120);
            assertThat(r.holidayMinutes()).isEqualTo(330);
        }

        @Test
        @DisplayName("가산이 같으면 시급이 낮은 시간에 쉼: 5인 미만 12/31 22:00~1/1 03:00 → 12/31 중 가운데에 가까운 23:30~24:00, 90분 × 10,320 + 180분 × 10,700 = 47,580원")
        void underFiveBreakAtLowerWage() {
            PayrollResult r = input().workforce(WorkforceSize.UNDER_FIVE)
                    .worked(overnight(day(31), "22:00", "03:00", 30)).calculate();

            assertWon(r.amounts().base(), 47_580);
        }

        @Test
        @DisplayName("월 중 시급 인상일에 걸친 근무도 시급이 낮은 날에 쉼: 12/15 22:00~12/16 03:00 휴게 60분, 12/16부터 11,000원 → 60분 × 10,320 + 180분 × 11,000 = 43,320원")
        void breakAtLowerWageAcrossRaise() {
            PayrollResult r = input().workforce(WorkforceSize.UNDER_FIVE)
                    .wages(new WageTable(List.of(
                            new WageTable.Entry(LocalDate.of(2020, 1, 1), bd(10_320)),
                            new WageTable.Entry(day(16), bd(11_000))), List.of()))
                    .worked(overnight(day(15), "22:00", "03:00", 60)).calculate();

            assertWon(r.amounts().base(), 43_320);
        }

        @Test
        @DisplayName("06시가 끝: 05:00~07:00 → 야간 60분")
        void endsAtSix() {
            assertThat(input().worked(shift(day(7), "05:00", "07:00", 0)).calculate().nightMinutes()).isEqualTo(60);
        }

        @Test
        @DisplayName("연장이면서 야간이면 각각 가산 (14:00~24:00 → 22~24시 2시간이 연장 + 야간)")
        void overtimeAndNightBothApply() {
            PayrollResult r = input().worked(overnight(day(7), "14:00", "00:00", 0)).calculate();

            assertWon(r.amounts().overtime(), 10_320);
            assertWon(r.amounts().night(), 10_320);
        }
    }

    // ---------- 휴일 ----------

    @Nested
    @DisplayName("휴일근로 가산 (근로기준법 제56조 제2항: 8시간 이내 50%, 초과 100%), 5인 이상 AND 초단시간 아님(제18조 제3항)")
    class Holiday {

        /** 12/21~12/27 주의 소정근로를 15시간 이상으로 (월~수 5시간씩) */
        Input regularWeek() {
            Input in = input();
            for (int d = 21; d <= 23; d++) {
                in.scheduled(new ScheduledShift(day(d), 300, Attendance.ATTENDED));
            }
            return in;
        }

        @Test
        @DisplayName("설계 3.5 ① 주 15시간 이상: 공휴일 10:00~16:00 → 6시간 × 50% = 30,960원")
        void sixHours() {
            PayrollResult r = regularWeek().worked(shift(XMAS, "10:00", "16:00", 0)).calculate();

            assertThat(r.holidayMinutes()).isEqualTo(360);
            assertWon(r.amounts().holiday(), 30_960);
        }

        @Test
        @DisplayName("설계 3.5 ② 주 15시간 이상: 09:00~20:00 휴게 1시간(10시간) → 8시간 × 50% + 2시간 × 100% = 61,920원, 연장과 중복 없음")
        void overEightHours() {
            PayrollResult r = regularWeek().worked(shift(XMAS, "09:00", "20:00", 60)).calculate();

            assertThat(r.holidayMinutes()).isEqualTo(480);
            assertThat(r.holidayOver8Minutes()).isEqualTo(120);
            assertWon(r.amounts().holiday(), 61_920);
            assertThat(r.overtimeMinutes()).isZero();
        }

        @Test
        @DisplayName("초단시간(주 소정 15시간 미만)은 휴일 가산 없음 (제18조 제3항 → 제55조 미적용) ①: 0원")
        void ultraShortSixHours() {
            PayrollResult r = input()
                    .scheduled(new ScheduledShift(XMAS, 360, Attendance.ATTENDED))
                    .worked(shift(XMAS, "10:00", "16:00", 0)).calculate();

            assertThat(r.holidayMinutes()).isZero();
            assertWon(r.amounts().holiday(), 0);
        }

        @Test
        @DisplayName("초단시간 ②: 휴일이 아니므로 10시간 근무의 2시간은 1일 연장 가산(제56조 제1항은 적용) → 10,320원")
        void ultraShortTenHoursIsOvertime() {
            PayrollResult r = input()
                    .scheduled(new ScheduledShift(XMAS, 600, Attendance.ATTENDED))
                    .worked(shift(XMAS, "09:00", "20:00", 60)).calculate();

            assertWon(r.amounts().holiday(), 0);
            assertWon(r.amounts().overtime(), 10_320);
        }

        @Test
        @DisplayName("지정한 주휴일 근로도 휴일근로 (일요일 지정, 12/13 10:00~14:00 → 4시간 × 50% = 20,640원)")
        void designatedWeeklyHoliday() {
            Input in = input().weeklyHoliday(DayOfWeek.SUNDAY);
            spread(in, 7, 1200, Attendance.ATTENDED);
            PayrollResult r = in.worked(shift(day(13), "10:00", "14:00", 0)).calculate();

            assertWon(r.amounts().holiday(), 20_640);
        }

        @Test
        @DisplayName("주휴일을 지정하지 않으면 일요일 근무는 휴일근로가 아니다")
        void noDesignatedWeeklyHoliday() {
            Input in = input();
            spread(in, 7, 1200, Attendance.ATTENDED);
            assertWon(in.worked(shift(day(13), "10:00", "14:00", 0)).calculate().amounts().holiday(), 0);
        }
    }

    // ---------- 5인 미만 / 이상 ----------

    @Test
    @DisplayName("5인 미만은 연장·야간·휴일 가산 0, 기본급·주휴는 같다 (제11조 제2항, 시행령 제7조 별표1)")
    void underFiveHasNoPremiums() {
        Input over = premiumMonth(WorkforceSize.FIVE_OR_MORE);
        Input under = premiumMonth(WorkforceSize.UNDER_FIVE);
        PayrollResult o = over.calculate();
        PayrollResult u = under.calculate();

        assertThat(o.amounts().overtime().signum() + o.amounts().night().signum() + o.amounts().holiday().signum()).isEqualTo(3);
        assertWon(u.amounts().overtime(), 0);
        assertWon(u.amounts().night(), 0);
        assertWon(u.amounts().holiday(), 0);
        assertThat(u.amounts().base()).isEqualByComparingTo(o.amounts().base());
        assertThat(u.amounts().weeklyHoliday()).isEqualByComparingTo(o.amounts().weeklyHoliday());
    }

    @Test
    @DisplayName("반영 안 된 항목: 5인 이상이면 쉬는 공휴일 유급 임금(제55조 제2항)·단시간 초과 가산(기간제법 제6조 제3항), 5인 미만은 없음")
    void excludedItems() {
        assertThat(input().calculate().excludedItems())
                .containsExactly(ExcludedItem.PUBLIC_HOLIDAY_PAID_LEAVE, ExcludedItem.PART_TIME_OVERTIME_PREMIUM);
        assertThat(input().workforce(WorkforceSize.UNDER_FIVE).calculate().excludedItems()).isEmpty();
    }

    @Test
    @DisplayName("5인 이상 여부를 안 골랐으면 가산 없이 계산하고 WORKFORCE_SIZE_NOT_SET")
    void workforceNotSet() {
        PayrollResult r = input().workforce(null).worked(shift(day(7), "09:00", "19:00", 0)).calculate();

        assertWon(r.amounts().overtime(), 0);
        assertThat(r.warnings()).contains(PayrollWarning.WORKFORCE_SIZE_NOT_SET);
    }

    // ---------- 연도 경계 ----------

    @Nested
    @DisplayName("연도 넘는 근무 (설계 4장): 12/31 22:00~1/1 03:00 휴게 30분, 휴게는 가산이 적게 붙는 시간에")
    class YearBoundary {

        WorkedShift yearEnd() {
            return overnight(day(31), "22:00", "03:00", 30);
        }

        /** 12/28~1/3 주 소정근로 15시간 이상 */
        Input regularWeek(YearMonth month) {
            Input in = input().month(month);
            for (int d = 28; d <= 30; d++) {
                in.scheduled(new ScheduledShift(day(d), 300, Attendance.ATTENDED));
            }
            return in.scheduled(new ScheduledShift(day(31), 270, Attendance.ATTENDED)).worked(yearEnd());
        }

        @Test
        @DisplayName("㉮ 주 15시간 이상: 12/31은 야간만, 1/1은 야간+휴일 → 휴게는 12/31 23:30~24:00. 시급은 0시에서 나눔: 90분 × 10,320 + 180분 × 10,700 = 15,480 + 32,100 = 47,580원, 야간 7,740 + 16,050 = 23,790원")
        void splitsWageAtMidnight() {
            PayrollResult r = regularWeek(DEC).calculate();

            assertThat(r.workMinutes()).isEqualTo(270);
            assertWon(r.amounts().base(), 47_580);
            assertWon(r.amounts().night(), 23_790);
        }

        @Test
        @DisplayName("㉮ 주 15시간 이상: 1/1 00:00~03:00 180분이 휴일근로 → 180 × 10,700 × 50% = 16,050원")
        void holidayWhenRegular() {
            PayrollResult r = regularWeek(DEC).calculate();

            assertThat(r.holidayMinutes()).isEqualTo(180);
            assertWon(r.amounts().holiday(), 16_050);
        }

        @Test
        @DisplayName("㉯ 초단시간(그 주 소정 4시간 30분): 휴일 가산 0원(제18조 제3항). 전부 야간만(같은 단계)이라 시급이 낮은 12/31 23:30~24:00에 쉼 → 기본급 47,580원, 야간 23,790원")
        void noHolidayWhenUltraShort() {
            PayrollResult r = input()
                    .scheduled(new ScheduledShift(day(31), 270, Attendance.ATTENDED))
                    .worked(yearEnd()).calculate();

            assertWon(r.amounts().holiday(), 0);
            assertWon(r.amounts().base(), 47_580);
            assertWon(r.amounts().night(), 23_790);
        }

        @Test
        @DisplayName("귀속일(12/31) 기준으로 전부 12월 급여: 1월 계산에는 들어가지 않는다")
        void belongsToDecember() {
            assertThat(regularWeek(JAN).calculate().workMinutes()).isZero();
        }
    }

    // ---------- 퇴근 누락 ----------

    @Nested
    @DisplayName("퇴근 누락: 일정 종료까지 일한 것으로 추정 (설계 결정 11)")
    class MissingClockOut {

        @Test
        @DisplayName("09:00 출근, 일정 09~18시 휴게 1시간 → 8시간 추정, 금액에 추정 표시")
        void estimatesUntilScheduledEnd() {
            WorkedShift estimated = WorkedShift.estimateMissingClockOut(day(7), at(day(7), "09:00"),
                    at(day(7), "09:00"), at(day(7), "18:00"), 60).orElseThrow();
            PayrollResult r = input().worked(estimated).calculate();

            assertThat(estimated.workMinutes()).isEqualTo(480);
            assertThat(r.estimatedMinutes()).isEqualTo(480);
            assertThat(r.estimated()).isTrue();
            assertThat(r.warnings()).contains(PayrollWarning.MISSING_CLOCK_OUT_ESTIMATED);
        }

        @Test
        @DisplayName("13:00 지각 출근이면 체류 5시간이라 휴게 min(60, 법정 30) = 30분 → 4시간 30분 (WorkStatusPolicy와 같은 규칙)")
        void lateArrivalUsesShorterBreak() {
            WorkedShift estimated = WorkedShift.estimateMissingClockOut(day(7), at(day(7), "13:00"),
                    at(day(7), "09:00"), at(day(7), "18:00"), 60).orElseThrow();

            assertThat(estimated.workMinutes()).isEqualTo(270);
        }

        @Test
        @DisplayName("출근이 일정 종료 이후면 추정할 근무가 없다")
        void clockInAfterEnd() {
            assertThat(WorkedShift.estimateMissingClockOut(day(7), at(day(7), "18:30"),
                    at(day(7), "09:00"), at(day(7), "18:00"), 60)).isEmpty();
        }

        @Test
        @DisplayName("일정 외 근무의 퇴근 누락은 0으로 두고 UNSCHEDULED_MISSING_CLOCK_OUT")
        void unscheduledMissingWarns() {
            assertThat(input().unscheduledMissing(1).calculate().warnings())
                    .contains(PayrollWarning.UNSCHEDULED_MISSING_CLOCK_OUT);
        }
    }

    // ---------- 합산과 공제 ----------

    @Nested
    @DisplayName("공제 (설계 3.6): 10원 미만 버림")
    class Deductions {

        @Test
        @DisplayName("설계 합산 예시: 기본급 825,600 + 주휴 123,840 + 연장 10,320 + 야간 20,640 = 980,400원, 3.3% 공제 32,350 → 948,050원")
        void designCombinedExample() {
            Input in = input().deduction(DeductionType.BUSINESS_INCOME);
            // 주휴 3주 × 4시간: 12/7, 12/14 주는 월~금, 12/21 주는 성탄절(금)을 피해 월~목·토, 4시간씩
            for (LocalDate d : List.of(day(7), day(8), day(9), day(10), day(11), day(14), day(15), day(16), day(17),
                    day(18), day(21), day(22), day(23), day(24), day(26))) {
                in.scheduled(new ScheduledShift(d, 240, Attendance.ATTENDED)).worked(shift(d, "09:00", "13:00", 0));
            }
            // 남은 20시간: 연장 2시간(10:00~20:00), 야간 4시간(18:00~02:00), 2시간. 일요일이 1월이라 이 주 주휴는 12월에 없음
            in.worked(shift(day(28), "10:00", "20:00", 0))
                    .worked(overnight(day(29), "18:00", "02:00", 0))
                    .worked(shift(day(30), "09:00", "11:00", 0));
            PayrollResult r = in.calculate();

            assertThat(r.workMinutes()).isEqualTo(80 * 60);
            assertWon(r.amounts().base(), 825_600);
            assertWon(r.amounts().weeklyHoliday(), 123_840);
            assertWon(r.amounts().overtime(), 10_320);
            assertWon(r.amounts().night(), 20_640);
            assertWon(r.amounts().gross(), 980_400);
            assertWon(r.amounts().deductions().total(), 32_350);
            assertWon(r.amounts().net(), 948_050);
        }

        @Test
        @DisplayName("3.3%: 소득세 980,400 × 3% = 29,412 → 29,410, 지방소득세 29,410 × 10% = 2,941 → 2,940 (소득세법 제129조, 지방세법 제103조의13)")
        void businessIncome() {
            PayrollResult.Deductions d = PayrollDeductions.compute(bd(980_400), DeductionType.BUSINESS_INCOME, null).deductions();

            assertWon(d.incomeTax(), 29_410);
            assertWon(d.localIncomeTax(), 2_940);
            assertWon(d.total(), 32_350);
        }

        @Test
        @DisplayName("4대보험 근사 2026: 국민연금 46,560 · 건강 35,240 · 장기요양 4,630 · 고용 8,820 = 95,250원")
        void socialInsurance2026() {
            PayrollResult.Deductions d = PayrollDeductions.compute(bd(980_400), DeductionType.SOCIAL_INSURANCE, RATES_2026).deductions();

            assertWon(d.nationalPension(), 46_560);
            assertWon(d.healthInsurance(), 35_240);
            assertWon(d.longTermCare(), 4_630);
            assertWon(d.employmentInsurance(), 8_820);
            assertWon(d.total(), 95_250);
        }

        @Test
        @DisplayName("4대보험 근사 2027(잠정): 국민연금 5.0% 49,020 · 건강 35,240 · 장기요양 13.90% 4,890 · 고용 1.0% 9,800 = 98,950원")
        void socialInsurance2027() {
            PayrollResult.Deductions d = PayrollDeductions.compute(bd(980_400), DeductionType.SOCIAL_INSURANCE, RATES_2027).deductions();

            assertWon(d.nationalPension(), 49_020);
            assertWon(d.longTermCare(), 4_890);
            assertWon(d.employmentInsurance(), 9_800);
            assertWon(d.total(), 98_950);
        }

        @Test
        @DisplayName("4대보험인데 요율 표가 없으면 0원 + INSURANCE_RATES_UNKNOWN, 월 60시간 미만이면 INSURANCE_UNDER_60_HOURS")
        void socialInsuranceWarnings() {
            PayrollResult r = input().deduction(DeductionType.SOCIAL_INSURANCE)
                    .worked(shift(day(7), "09:00", "13:00", 0)).calculate();

            assertWon(r.amounts().deductions().total(), 0);
            assertThat(r.warnings()).contains(PayrollWarning.INSURANCE_RATES_UNKNOWN, PayrollWarning.INSURANCE_UNDER_60_HOURS);
        }

        @Test
        @DisplayName("10원 미만 버림 경계")
        void floorToTen() {
            assertWon(PayrollDeductions.floorToTen(new BigDecimal("4630.536")), 4_630);
            assertWon(PayrollDeductions.floorToTen(new BigDecimal("29419.99")), 29_410);
            assertWon(PayrollDeductions.floorToTen(BigDecimal.ZERO), 0);
        }
    }

    // ---------- 시급 표 ----------

    @Test
    @DisplayName("시급 이력: 직원 덮어쓰기 → 해제(null)면 매장 기본 → 매장 기본 변경, 이력 이전 날은 미설정")
    void wageTableResolution() {
        WageTable wages = new WageTable(
                List.of(new WageTable.Entry(LocalDate.of(2026, 1, 1), bd(10_320)),
                        new WageTable.Entry(LocalDate.of(2027, 1, 1), bd(10_700))),
                List.of(new WageTable.Entry(LocalDate.of(2026, 6, 1), bd(12_000)),
                        new WageTable.Entry(LocalDate.of(2026, 10, 1), null)));

        assertThat(wages.rateOn(LocalDate.of(2025, 12, 31))).isEmpty();
        assertThat(wages.rateOn(LocalDate.of(2026, 5, 31))).contains(bd(10_320));
        assertThat(wages.rateOn(LocalDate.of(2026, 7, 1))).contains(bd(12_000));
        assertThat(wages.rateOn(LocalDate.of(2026, 11, 1))).contains(bd(10_320));
        assertThat(wages.rateOn(LocalDate.of(2027, 2, 1))).contains(bd(10_700));
    }

    // ---------- 도우미 ----------

    /** 5인 이상이면 연장·야간·휴일이 모두 생기는 달: 공휴일 10시간 근무 + 평일 18:00~04:00 */
    static Input premiumMonth(WorkforceSize size) {
        Input in = input().workforce(size);
        spread(in, 21, 1200, Attendance.ATTENDED); // 12/21 주 소정 20시간
        return in.worked(shift(XMAS, "09:00", "20:00", 60))
                .worked(overnight(day(22), "18:00", "04:00", 0));
    }

    /** 그 주 월요일(day)부터 월~금에 소정근로 total분을 나눠 둔다 */
    static void spread(Input in, int mondayOfDecember, long total, Attendance attendance) {
        long each = total / 5;
        for (int i = 0; i < 5; i++) {
            long minutes = i == 4 ? total - each * 4 : each;
            in.scheduled(new ScheduledShift(day(mondayOfDecember).plusDays(i), minutes, attendance));
        }
    }

    static Input input() {
        return new Input();
    }

    static final class Input {
        YearMonth month = DEC;
        final List<WorkedShift> worked = new ArrayList<>();
        final List<ScheduledShift> scheduled = new ArrayList<>();
        WageTable wages = WAGES;
        DayOfWeek weeklyHoliday;
        WorkforceSize workforce = WorkforceSize.FIVE_OR_MORE;
        DeductionType deduction = DeductionType.NONE;
        SocialInsuranceRates rates;
        LocalDate employedUntil;
        int unscheduledMissing;

        Input month(YearMonth m) { month = m; return this; }
        Input worked(WorkedShift s) { worked.add(s); return this; }
        Input scheduled(ScheduledShift s) { scheduled.add(s); return this; }
        Input wages(WageTable w) { wages = w; return this; }
        Input weeklyHoliday(DayOfWeek d) { weeklyHoliday = d; return this; }
        Input workforce(WorkforceSize w) { workforce = w; return this; }
        Input deduction(DeductionType d) { deduction = d; return this; }
        Input employedUntil(LocalDate d) { employedUntil = d; return this; }
        Input unscheduledMissing(int n) { unscheduledMissing = n; return this; }

        PayrollResult calculate() {
            return PayrollCalculator.calculate(new PayrollInput(month, worked, scheduled, wages, MINIMUM,
                    Set.of(XMAS, NEW_YEAR), weeklyHoliday, workforce, deduction, rates, employedUntil, unscheduledMissing));
        }
    }

    static LocalDate day(int dayOfDecember) {
        return LocalDate.of(2026, 12, dayOfDecember);
    }

    static LocalDateTime at(LocalDate date, String time) {
        return LocalDateTime.of(date, java.time.LocalTime.parse(time));
    }

    static WorkedShift shift(LocalDate date, String start, String end, long breakMinutes) {
        return WorkedShift.completed(date, at(date, start), at(date, end), breakMinutes);
    }

    /** 다음 날 끝나는 근무 (귀속일은 시작일) */
    static WorkedShift overnight(LocalDate date, String start, String end, long breakMinutes) {
        return WorkedShift.completed(date, at(date, start), at(date.plusDays(1), end), breakMinutes);
    }

    static List<PayrollLine> lines(PayrollResult r, PayItem item) {
        return r.lines().stream().filter(l -> l.item() == item).toList();
    }

    static BigDecimal bd(long value) {
        return BigDecimal.valueOf(value);
    }

    static void assertWon(BigDecimal actual, long expected) {
        assertThat(actual).isEqualByComparingTo(BigDecimal.valueOf(expected));
    }
}
