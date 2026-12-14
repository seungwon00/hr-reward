package com.seungwon.hrreward.payroll.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * 한 직원 한 달 예상 급여 계산 (설계 docs/design/payroll.md 3장). DB·시각에 의존하지 않는 순수 함수.
 *
 * 일한 시간을 1분씩 시간순으로 보며 나눈다. 휴게는 기록이 없어서 가산이 붙지 않는 시간에 먼저 쉰 것으로 본다
 * (직원에게 불리하게 추정하지 않는다, 결정 3).
 * - 어느 달 급여인지·1일 8시간의 "하루": 근무 귀속일 (근무 시작일)
 * - 시급·최저임금·야간·휴일: 그 분의 실제 달력 날짜·시각 (연도·시급 변경일 0시에서 나뉜다)
 * 기본급은 모든 일한 분의 100%, 연장·야간·휴일 수당은 가산분만 더한다.
 * 금액은 줄(항목 × 시급)별 월 합계에서 원 미만을 한 번 반올림한다 (HALF_UP)
 */
public final class PayrollCalculator {

    /** 1일 8시간 (근로기준법 제50조 제2항) */
    static final int DAILY_REGULAR_MINUTES = 8 * 60;
    /** 1주 40시간 (제50조 제1항) */
    static final int WEEKLY_REGULAR_MINUTES = 40 * 60;
    /** 주 소정근로 15시간 미만은 초단시간: 주휴(제55조) 미적용 (제18조 제3항). 법은 4주 평균, 여기서는 주마다 판정 */
    static final long ULTRA_SHORT_LIMIT_MINUTES = 15 * 60;
    /** 휴일근로 8시간 초과분은 100% 가산 (제56조 제2항 제2호) */
    static final int HOLIDAY_BASE_MINUTES = 8 * 60;
    /** 주 52시간 (제53조 제1항) */
    static final long MAX_WEEKLY_MINUTES = 52 * 60;
    /** 4대보험 근사에서 월 60시간 미만이면 경고 */
    static final long INSURANCE_MIN_MONTHLY_MINUTES = 60 * 60;
    /** 야간 22시~06시 (제56조 제3항) */
    static final LocalTime NIGHT_START = LocalTime.of(22, 0);
    static final LocalTime NIGHT_END = LocalTime.of(6, 0);

    static final BigDecimal FULL = BigDecimal.ONE;
    static final BigDecimal HALF = new BigDecimal("0.5");
    private static final BigDecimal SIXTY = BigDecimal.valueOf(60);

    private PayrollCalculator() {
    }

    public static PayrollResult calculate(PayrollInput in) {
        return new Run(in).calculate();
    }

    /** 주의 시작(월요일) */
    static LocalDate weekStartOf(LocalDate day) {
        return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    static boolean isNight(LocalTime time) {
        return !time.isBefore(NIGHT_START) || time.isBefore(NIGHT_END);
    }

    // 한 번 계산하는 동안의 누적 상태
    private static final class Run {
        private final PayrollInput in;
        private final boolean premiums;
        private final Map<LocalDate, Long> scheduledByWeek = new HashMap<>();
        private final Set<PayrollWarning> warnings = EnumSet.noneOf(PayrollWarning.class);
        // (항목, 시급) → 분 수 (항목 순, 시급 순)
        private final Map<PayItem, TreeMap<BigDecimal, Long>> minutesByLine = new TreeMap<>();
        private final List<PayrollLine> weeklyHolidayLines = new ArrayList<>();
        private boolean wageMissing;
        private long workMinutes;
        private long estimatedMinutes;
        private long overtimeMinutes;
        private long nightMinutes;
        private long holidayMinutes;
        private long holidayOver8Minutes;
        private BigDecimal weeklyHolidayMinutes = BigDecimal.ZERO;

        Run(PayrollInput in) {
            this.in = in;
            this.premiums = in.workforceSize() == WorkforceSize.FIVE_OR_MORE;
            if (in.workforceSize() == null) {
                warnings.add(PayrollWarning.WORKFORCE_SIZE_NOT_SET);
            }
            for (ScheduledShift s : in.scheduled()) {
                scheduledByWeek.merge(weekStartOf(s.date()), s.scheduledMinutes(), Long::sum);
            }
        }

        PayrollResult calculate() {
            classifyWorkedMinutes();
            addWeeklyHolidays();
            if (in.unscheduledMissingClockOuts() > 0) {
                warnings.add(PayrollWarning.UNSCHEDULED_MISSING_CLOCK_OUT);
            }
            if (estimatedMinutes > 0) {
                warnings.add(PayrollWarning.MISSING_CLOCK_OUT_ESTIMATED);
            }
            if (in.deductionType() == DeductionType.SOCIAL_INSURANCE && workMinutes < INSURANCE_MIN_MONTHLY_MINUTES) {
                warnings.add(PayrollWarning.INSURANCE_UNDER_60_HOURS);
            }
            List<ExcludedItem> excluded = premiums
                    ? List.of(ExcludedItem.PUBLIC_HOLIDAY_PAID_LEAVE, ExcludedItem.PART_TIME_OVERTIME_PREMIUM)
                    : List.of();
            if (wageMissing) {
                warnings.add(PayrollWarning.WAGE_NOT_SET);
                return result(null, List.of(), excluded);
            }

            List<PayrollLine> lines = new ArrayList<>(minuteLines());
            lines.addAll(weeklyHolidayLines);
            lines.sort(Comparator.comparing(PayrollLine::item));
            BigDecimal base = sum(lines, PayItem.BASE);
            BigDecimal weekly = sum(lines, PayItem.WEEKLY_HOLIDAY);
            BigDecimal overtime = sum(lines, PayItem.OVERTIME);
            BigDecimal night = sum(lines, PayItem.NIGHT);
            BigDecimal holiday = sum(lines, PayItem.HOLIDAY).add(sum(lines, PayItem.HOLIDAY_OVER8));
            BigDecimal gross = base.add(weekly).add(overtime).add(night).add(holiday);

            PayrollDeductions.Result deductions = PayrollDeductions.compute(gross, in.deductionType(), in.insuranceRates());
            if (deductions == null) {
                warnings.add(PayrollWarning.INSURANCE_RATES_UNKNOWN);
                deductions = PayrollDeductions.compute(gross, DeductionType.NONE, null);
            }
            lines.addAll(deductions.lines());
            BigDecimal net = gross.subtract(deductions.deductions().total());
            return result(new PayrollResult.Amounts(base, weekly, overtime, night, holiday, gross,
                    deductions.deductions(), net), lines, excluded);
        }

        /**
         * 일한 1분마다: 연장(1일 8시간·주 40시간 누적 초과) · 야간 · 휴일을 판정한다.
         * 연장 판정은 지나간 시간만 본다 → 주가 다음 달로 넘어가도 이번 달 분의 판정이 바뀌지 않는다.
         * 휴일근로 분은 연장으로 세지 않고 휴일 가산만 한다 (중복 가산 없음, 제56조 제2항)
         */
        private void classifyWorkedMinutes() {
            Map<LocalDate, Integer> dayRegular = new HashMap<>();
            Map<LocalDate, Integer> weekRegular = new HashMap<>();
            Map<LocalDate, Integer> holidayWorked = new HashMap<>();
            Map<LocalDate, Long> weekWorked = new HashMap<>();

            List<Minute> minutes = new ArrayList<>();
            for (WorkedShift shift : in.worked()) {
                for (LocalDateTime t : workedMinutes(shift)) {
                    minutes.add(new Minute(t, shift.attributedDate(), shift.estimated()));
                }
            }
            minutes.sort(Comparator.comparing(Minute::at));

            for (Minute m : minutes) {
                LocalDate day = m.at().toLocalDate();
                LocalDate attributedWeek = weekStartOf(m.attributed());
                weekWorked.merge(attributedWeek, 1L, Long::sum);

                boolean holiday = isPremiumHoliday(day);
                boolean overtime = false;
                boolean holidayOver8 = false;
                if (holiday) {
                    holidayOver8 = holidayWorked.merge(day, 1, Integer::sum) > HOLIDAY_BASE_MINUTES;
                } else {
                    int dayCount = dayRegular.getOrDefault(m.attributed(), 0);
                    int weekCount = weekRegular.getOrDefault(attributedWeek, 0);
                    if (dayCount >= DAILY_REGULAR_MINUTES || weekCount >= WEEKLY_REGULAR_MINUTES) {
                        overtime = true;
                    } else {
                        dayRegular.put(m.attributed(), dayCount + 1);
                        weekRegular.put(attributedWeek, weekCount + 1);
                    }
                }

                if (!YearMonth.from(m.attributed()).equals(in.month())) {
                    continue;
                }
                workMinutes++;
                if (m.estimated()) {
                    estimatedMinutes++;
                }
                Optional<BigDecimal> wage = in.wages().rateOn(day);
                checkMinimumWage(day, wage);
                if (wage.isEmpty()) {
                    wageMissing = true;
                }
                add(PayItem.BASE, wage);
                if (premiums && overtime) {
                    overtimeMinutes++;
                    add(PayItem.OVERTIME, wage);
                }
                if (premiums && isNight(m.at().toLocalTime())) {
                    nightMinutes++;
                    add(PayItem.NIGHT, wage);
                }
                if (holiday && holidayOver8) {
                    holidayOver8Minutes++;
                    add(PayItem.HOLIDAY_OVER8, wage);
                } else if (holiday) {
                    holidayMinutes++;
                    add(PayItem.HOLIDAY, wage);
                }
            }

            weekWorked.forEach((week, worked) -> {
                if (worked > MAX_WEEKLY_MINUTES && overlapsMonth(week)) {
                    warnings.add(PayrollWarning.OVER_52_HOURS);
                }
            });
        }

        /**
         * 휴게 배치 (결정 3): 실제 휴게 시각이 없으므로 가산이 적게 붙는 분부터 쉰 것으로 본다.
         * 단계: 0 = 가산 없음(주간·평일), 1 = 야간 또는 휴일, 2 = 야간이면서 휴일. 같은 단계에서는 그 분의 시급이
         * 낮은 분부터(연도·시급 변경일이 걸친 근무), 그다음 근무 구간 가운데에 가까운 분부터(같으면 이른 분).
         * 가산 시간대밖에 없으면 그 안에서 같은 규칙으로 배치한다. 시급이 없는 날의 분은 맨 나중에 쉰다
         * (시급 미설정 경고가 휴게 배치로 가려지지 않게)
         */
        private List<LocalDateTime> workedMinutes(WorkedShift shift) {
            List<LocalDateTime> all = shift.minuteStarts();
            if (shift.breakMinutes() == 0) {
                return all;
            }
            double middle = all.size() / 2.0;
            List<Integer> order = new ArrayList<>();
            for (int i = 0; i < all.size(); i++) {
                order.add(i);
            }
            Map<LocalDate, BigDecimal> wageByDate = new HashMap<>();
            order.sort(Comparator.<Integer>comparingInt(i -> premiumTier(all.get(i)))
                    .thenComparing(i -> wageByDate.computeIfAbsent(all.get(i).toLocalDate(),
                                    d -> in.wages().rateOn(d).orElse(null)),
                            Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparingDouble(i -> Math.abs(i + 0.5 - middle))
                    .thenComparingInt(i -> i));
            Set<Integer> rest = new HashSet<>(order.subList(0, (int) shift.breakMinutes()));
            List<LocalDateTime> worked = new ArrayList<>(all.size() - rest.size());
            for (int i = 0; i < all.size(); i++) {
                if (!rest.contains(i)) {
                    worked.add(all.get(i));
                }
            }
            return worked;
        }

        private int premiumTier(LocalDateTime minute) {
            int tier = premiums && isNight(minute.toLocalTime()) ? 1 : 0;
            return tier + (isPremiumHoliday(minute.toLocalDate()) ? 1 : 0);
        }

        /**
         * 휴일 가산 대상인 휴일인가: 5인 이상 AND 그 주 소정근로 15시간 이상(초단시간은 제55조 휴일 미적용, 제18조 제3항)
         * AND (관공서 공휴일(노동절·대체·선거·임시 포함) OR 그 직원의 주휴일)
         */
        private boolean isPremiumHoliday(LocalDate day) {
            if (!premiums || isUltraShortWeek(weekStartOf(day))) {
                return false;
            }
            return in.holidays().contains(day) || day.getDayOfWeek() == in.weeklyHoliday();
        }

        private boolean isUltraShortWeek(LocalDate weekStart) {
            return scheduledByWeek.getOrDefault(weekStart, 0L) < ULTRA_SHORT_LIMIT_MINUTES;
        }

        /**
         * 주휴수당 (제55조 제1항, 시행령 제30조 제1항, 제18조 제3항): 그 주 일요일이 이 달인 주마다.
         * 주 소정근로 15시간 이상 + 개근(결근 없음, 지각·조퇴는 개근)이면
         * 주휴 시간 = min(소정근로, 40시간) ÷ 40 × 8시간, 시급은 그 주 일요일의 시급.
         * 그 주 일요일까지 재직하지 않으면 없다. 아직 지나지 않은 근무가 있으면 개근 예정으로 넣고 경고
         */
        private void addWeeklyHolidays() {
            LocalDate firstSunday = in.month().atDay(1).with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
            for (LocalDate sunday = firstSunday; !sunday.isAfter(in.month().atEndOfMonth()); sunday = sunday.plusWeeks(1)) {
                LocalDate weekStart = sunday.minusDays(6);
                long scheduled = scheduledByWeek.getOrDefault(weekStart, 0L);
                if (scheduled < ULTRA_SHORT_LIMIT_MINUTES || hasAttendance(weekStart, ScheduledShift.Attendance.ABSENT)) {
                    continue;
                }
                if (in.employedUntil() != null && in.employedUntil().isBefore(sunday)) {
                    continue;
                }
                if (hasAttendance(weekStart, ScheduledShift.Attendance.UPCOMING)) {
                    warnings.add(PayrollWarning.WEEKLY_HOLIDAY_PENDING);
                }
                long capped = Math.min(scheduled, WEEKLY_REGULAR_MINUTES);
                // min(소정, 40시간) ÷ 40 × 8시간 = capped ÷ 5 (분)
                BigDecimal paidMinutes = BigDecimal.valueOf(capped).divide(BigDecimal.valueOf(5), 2, RoundingMode.UNNECESSARY);
                weeklyHolidayMinutes = weeklyHolidayMinutes.add(paidMinutes);
                Optional<BigDecimal> wage = in.wages().rateOn(sunday);
                if (wage.isEmpty()) {
                    wageMissing = true;
                    continue;
                }
                BigDecimal amount = paidMinutes.multiply(wage.get()).divide(SIXTY, 0, RoundingMode.HALF_UP);
                String note = "%s~%s 주 %s ÷ 40시간 × 8시간 = %s × %s".formatted(
                        shortDate(weekStart), shortDate(sunday), hours(BigDecimal.valueOf(capped)),
                        hours(paidMinutes), won(wage.get()));
                weeklyHolidayLines.add(PayrollLine.pay(PayItem.WEEKLY_HOLIDAY, paidMinutes, wage.get(), FULL, amount, note));
            }
        }

        private boolean hasAttendance(LocalDate weekStart, ScheduledShift.Attendance attendance) {
            return in.scheduled().stream()
                    .anyMatch(s -> weekStartOf(s.date()).equals(weekStart) && s.attendance() == attendance);
        }

        private void checkMinimumWage(LocalDate day, Optional<BigDecimal> wage) {
            Optional<BigDecimal> minimum = in.minimumWages().of(day.getYear());
            if (minimum.isEmpty()) {
                warnings.add(PayrollWarning.MINIMUM_WAGE_UNKNOWN);
            } else if (wage.isPresent() && wage.get().compareTo(minimum.get()) < 0) {
                warnings.add(PayrollWarning.BELOW_MINIMUM_WAGE);
            }
        }

        private void add(PayItem item, Optional<BigDecimal> wage) {
            wage.ifPresent(w -> minutesByLine.computeIfAbsent(item, k -> new TreeMap<>()).merge(w, 1L, Long::sum));
        }

        private List<PayrollLine> minuteLines() {
            List<PayrollLine> lines = new ArrayList<>();
            minutesByLine.forEach((item, byWage) -> byWage.forEach((wage, minutes) -> {
                BigDecimal multiplier = multiplierOf(item);
                BigDecimal m = BigDecimal.valueOf(minutes);
                BigDecimal amount = m.multiply(wage).multiply(multiplier).divide(SIXTY, 0, RoundingMode.HALF_UP);
                String note = multiplier.compareTo(FULL) == 0 && item == PayItem.BASE
                        ? "%s × %s".formatted(hours(m), won(wage))
                        : "%s × %s × %s".formatted(hours(m), won(wage), multiplier.stripTrailingZeros().toPlainString());
                lines.add(PayrollLine.pay(item, m, wage, multiplier, amount, note));
            }));
            return lines;
        }

        private static BigDecimal multiplierOf(PayItem item) {
            return switch (item) {
                case BASE, HOLIDAY_OVER8 -> FULL;
                case OVERTIME, NIGHT, HOLIDAY -> HALF;
                default -> throw new IllegalArgumentException("분 단위 항목이 아니다: " + item);
            };
        }

        private boolean overlapsMonth(LocalDate weekStart) {
            return !weekStart.plusDays(6).isBefore(in.month().atDay(1)) && !weekStart.isAfter(in.month().atEndOfMonth());
        }

        private PayrollResult result(PayrollResult.Amounts amounts, List<PayrollLine> lines, List<ExcludedItem> excluded) {
            return new PayrollResult(workMinutes, estimatedMinutes, overtimeMinutes, nightMinutes, holidayMinutes,
                    holidayOver8Minutes, weeklyHolidayMinutes, amounts, lines, Set.copyOf(warnings), excluded);
        }
    }

    private record Minute(LocalDateTime at, LocalDate attributed, boolean estimated) {
    }

    private static BigDecimal sum(List<PayrollLine> lines, PayItem item) {
        return lines.stream().filter(l -> l.item() == item).map(PayrollLine::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** "87시간 30분", "3시간 12분" (분이 소수면 버린 값으로 표시) */
    static String hours(BigDecimal minutes) {
        long total = minutes.setScale(0, RoundingMode.DOWN).longValue();
        long h = total / 60;
        long m = total % 60;
        return m == 0 ? h + "시간" : h + "시간 " + m + "분";
    }

    static String won(BigDecimal amount) {
        return NumberFormat.getNumberInstance(Locale.KOREA).format(amount) + "원";
    }

    private static String shortDate(LocalDate day) {
        return day.getMonthValue() + "/" + day.getDayOfMonth();
    }
}
