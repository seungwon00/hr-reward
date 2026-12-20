import { breakLabel, hoursLabel, isWeeklyHolidayAllowanceEligible, legalMinimumBreakMinutes } from '@/lib/schedule';

// 랜딩 예시 화면(components/landing/demos)의 숫자. 실제 기능의 계산 함수로 만들어 서로 맞게 둔다.
// 이름은 "직원 A"·"강사 A"나 흔한 이름만 쓴다

/** 예시 시급 (2026년 최저임금) */
export const DEMO_HOURLY_WAGE = 10_320;

export const won = (n: number) => `${n.toLocaleString()}원`;

interface Shift { start: string; end: string; minutes: number }
const shift = (start: string, end: string): Shift => {
  const toMin = (t: string) => Number(t.slice(0, 2)) * 60 + Number(t.slice(3));
  return { start, end, minutes: toMin(end) - toMin(start) };
};
/** 휴게를 뺀 실근무 (근무 길이에 맞는 법정 최소 휴게) */
const worked = (s: Shift) => s.minutes - legalMinimumBreakMinutes(s.minutes);

const DAY = shift('09:00', '18:00');
const EVENING = shift('18:00', '22:00');

export const DEMO_WEEK = ['월', '화', '수', '목', '금', '토', '일'];

/** 매장 근무표 한 주. 합계와 주휴 대상은 실제 판정 함수로 */
export const DEMO_SCHEDULE = [
  { name: '직원 A', shifts: [DAY, DAY, null, DAY, DAY, null, null] },
  { name: '직원 B', shifts: [null, EVENING, EVENING, EVENING, EVENING, EVENING, null] },
  { name: '직원 C', shifts: [EVENING, null, null, EVENING, null, null, EVENING] },
].map((row) => {
  const weekly = row.shifts.reduce((sum, s) => sum + (s ? worked(s) : 0), 0);
  return { ...row, weekly, weeklyLabel: hoursLabel(weekly), eligible: isWeeklyHolidayAllowanceEligible(weekly) };
});

/** 직원 A의 오늘 근무와 이번 주 합계 (근무표 첫 줄과 같다) */
export const DEMO_MEMBER = {
  name: DEMO_SCHEDULE[0].name,
  today: `${DAY.start}–${DAY.end}`,
  breakLabel: breakLabel(legalMinimumBreakMinutes(DAY.minutes)),
  weeklyLabel: DEMO_SCHEDULE[0].weeklyLabel,
  eligible: DEMO_SCHEDULE[0].eligible,
};

/** 직원 A의 한 달(4주) 임금명세서: 기본급 + 주휴수당 (주휴 = 주 근무시간 / 40 × 8시간) */
export const DEMO_PAYSLIP = (() => {
  const weeklyHours = DEMO_SCHEDULE[0].weekly / 60;
  const weeks = 4;
  const baseHours = weeklyHours * weeks;
  const holidayHours = (weeklyHours / 40) * 8 * weeks;
  const basePay = Math.round(baseHours * DEMO_HOURLY_WAGE);
  const holidayPay = Math.round(holidayHours * DEMO_HOURLY_WAGE);
  return { name: DEMO_SCHEDULE[0].name, baseHours, holidayHours, basePay, holidayPay, total: basePay + holidayPay };
})();

/** 학원 출석 보상 규칙: 출석 3번마다 10점 ("간식") */
export const DEMO_RULE = { name: '간식', every: 3, points: 10 };

/**
 * 김민준: 오늘 등원이 이번 기간 9번째 출석 → 3번째 적립(+10점). 교환은 아직 없어 잔액 = 적립 합계
 */
export const DEMO_STUDENT = (() => {
  const attendance = 9;
  const awards = Math.floor(attendance / DEMO_RULE.every);
  return {
    name: '김민준',
    checkInAt: '14:56',
    attendance,
    earnedNow: attendance % DEMO_RULE.every === 0 ? DEMO_RULE.points : 0,
    balance: awards * DEMO_RULE.points,
    remaining: DEMO_RULE.every - (attendance % DEMO_RULE.every),
    /** 적립 내역 (최신순) */
    ledger: Array.from({ length: awards }, (_, i) => ({ date: ['12/15', '12/10', '12/05'][i], amount: DEMO_RULE.points })),
    pin: '5821',
  };
})();

/** 교환 상품: 지금 잔액으로 바꿀 수 있는 값 */
export const DEMO_EXCHANGE_ITEM = { name: '과자 1봉', price: 30 };

/** 강사 A: 14:00–22:00 수업, 한 달 16일 */
export const DEMO_TEACHER = (() => {
  const s = shift('14:00', '22:00');
  const days = 16;
  const hours = (worked(s) / 60) * days;
  return {
    today: `${s.start}–${s.end}`,
    breakLabel: breakLabel(legalMinimumBreakMinutes(s.minutes)),
    hours,
    expectedPay: Math.round(hours * DEMO_HOURLY_WAGE),
  };
})();

/** 매장 보상 규칙 "한 달 누적 근무 60시간 → 음료 1잔 무료". 한 달 = 근무표 주 합계 × 4주 */
export const DEMO_REWARD = (() => {
  const thresholdHours = 60;
  return {
    thresholdHours,
    coupon: '음료 1잔 무료',
    rows: DEMO_SCHEDULE.map((r) => {
      const monthlyHours = (r.weekly / 60) * 4;
      return { name: r.name, monthlyHours, eligible: monthlyHours >= thresholdHours };
    }),
  };
})();

/** 월 근태 마감 요약 (근무표 × 4주). 지각은 직원 B 한 번 (오늘 출퇴근 현황의 09:12 출근) */
export const DEMO_CLOSING = DEMO_SCHEDULE.map((r) => ({
  name: r.name,
  days: r.shifts.filter(Boolean).length * 4,
  hours: (r.weekly / 60) * 4,
  late: r.name === '직원 B' ? 1 : 0,
}));

/** 원장님이 보는 강사 급여 (12월 예상). 강사 A는 강사 화면의 예상 급여와 같다 */
export const DEMO_STAFF_PAY = [
  { name: '강사 A', shift: shift('14:00', '22:00'), days: 16 },
  { name: '강사 B', shift: shift('17:00', '21:00'), days: 16 },
  { name: '강사 C', shift: shift('15:00', '19:00'), days: 8 },
].map(({ name, shift: s, days }) => {
  const hours = (worked(s) / 60) * days;
  return { name, hours, pay: Math.round(hours * DEMO_HOURLY_WAGE) };
});
