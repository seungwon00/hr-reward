import type {
  DayOfWeek, DeductionType, ExcludedItem, PayItem, PayLine, PaySettings, PayrollWarning, WorkforceSize,
} from '@/api/payroll';
import type { ClosingPayrollWarning } from '@/api/closing';
import { hoursLabel } from '@/lib/schedule';

// 급여 화면 공통 표기와 안내 문구 (설계 docs/design/payroll.md 6장)

/** 1234567 → "1,234,567원" */
export const wonLabel = (amount: number) => `${amount.toLocaleString('ko-KR')}원`;

/** 분 → "4시간 30분". 주휴처럼 소수 분이 있으면 버린다 (계산은 서버 금액 그대로) */
export const minutesLabel = (minutes: number) => hoursLabel(Math.floor(minutes));

export const PAY_ITEM_LABEL: Record<PayItem, string> = {
  BASE: '기본급',
  WEEKLY_HOLIDAY: '주휴수당',
  OVERTIME: '연장근로 가산',
  NIGHT: '야간근로 가산',
  HOLIDAY: '휴일근로 가산',
  HOLIDAY_OVER8: '휴일근로 가산 (8시간 초과)',
  INCOME_TAX: '소득세',
  LOCAL_INCOME_TAX: '지방소득세',
  NATIONAL_PENSION: '국민연금',
  HEALTH_INSURANCE: '건강보험',
  LONG_TERM_CARE: '장기요양보험',
  EMPLOYMENT_INSURANCE: '고용보험',
};

export const isDeductionItem = (item: PayItem) =>
  ['INCOME_TAX', 'LOCAL_INCOME_TAX', 'NATIONAL_PENSION', 'HEALTH_INSURANCE', 'LONG_TERM_CARE', 'EMPLOYMENT_INSURANCE']
    .includes(item);

export const DEDUCTION_LABEL: Record<DeductionType, string> = {
  NONE: '공제 없음',
  BUSINESS_INCOME: '3.3% (사업소득)',
  SOCIAL_INSURANCE: '4대보험 (근사치)',
};

export const WORKFORCE_LABEL: Record<WorkforceSize, string> = {
  UNDER_FIVE: '5인 미만',
  FIVE_OR_MORE: '5인 이상',
};

export const DAY_OF_WEEK_LABEL: Record<DayOfWeek, string> = {
  MONDAY: '월요일', TUESDAY: '화요일', WEDNESDAY: '수요일', THURSDAY: '목요일',
  FRIDAY: '금요일', SATURDAY: '토요일', SUNDAY: '일요일',
};

export const DAYS_OF_WEEK = Object.keys(DAY_OF_WEEK_LABEL) as DayOfWeek[];

export const EXCLUDED_ITEM_LABEL: Record<ExcludedItem, string> = {
  PUBLIC_HOLIDAY_PAID_LEAVE: '쉬는 공휴일의 유급휴일 임금',
  PART_TIME_OVERTIME_PREMIUM: '단시간근로자 소정근로시간 초과 가산',
};

/** 미리보기 행 경고 (사장님 인건비 표·직원 카드) */
export const WARNING_LABEL: Record<PayrollWarning, string> = {
  WAGE_NOT_SET: '시급이 정해지지 않은 근무가 있어요',
  BELOW_MINIMUM_WAGE: '최저임금보다 낮은 시급이 있어요',
  MINIMUM_WAGE_UNKNOWN: '최저임금 표가 없는 해의 근무가 있어요',
  WORKFORCE_SIZE_NOT_SET: '사업장 규모(5인 이상 여부)를 고르지 않아 가산 없이 계산했어요',
  MISSING_CLOCK_OUT_ESTIMATED: '퇴근 기록이 없는 근무는 일정대로 계산했어요',
  UNSCHEDULED_MISSING_CLOCK_OUT: '일정 외 근무의 퇴근 누락은 0시간으로 계산했어요',
  WEEKLY_HOLIDAY_PENDING: '남은 근무를 마치는 것으로 보고 주휴수당을 넣었어요',
  OVER_52_HOURS: '주 52시간을 넘은 주가 있어요',
  INSURANCE_UNDER_60_HOURS: '월 60시간 미만이라 실제로는 4대보험 대상이 아닐 수 있어요',
  INSURANCE_RATES_UNKNOWN: '그 해 4대보험 요율이 없어 보험료를 0원으로 두었어요',
};

// 화면 안내 문구 (설계 결정 3, 3.2, 3.6)
export const NOTES = {
  estimate: '근태 기록 기준 예상 금액이에요. 실제 지급액은 마감 후 확정된 명세서를 확인하세요.',
  breakPlacement: '휴게는 가산 없는 시간에 쉰 것으로 계산해요.',
  weekly15Hours: '주휴수당은 매주 근무표 기준 15시간 이상이면 넣어요. 법은 4주 평균으로 보기 때문에 실제와 다를 수 있어요.',
  businessIncome: '3.3%는 사업소득 원천징수예요. 근로계약을 맺고 일하면 보통 근로소득(4대보험)이 맞아요.',
  socialInsurance: '4대보험은 지급 총액 × 요율로 계산한 근사치예요. 근로소득세는 계산하지 않아요.',
  employerInsurance: '사업주 부담 보험료는 빠져 있어요.',
} as const;

/** 공제 방식별 안내 (없으면 null) */
export const deductionNote = (type: DeductionType): string | null =>
  type === 'BUSINESS_INCOME' ? NOTES.businessIncome : type === 'SOCIAL_INSURANCE' ? NOTES.socialInsurance : null;

/** "다음 달 10일", "그 달 25일" (31일은 그 달에 없으면 말일) */
export const payDayLabel = (settings: Pick<PaySettings, 'payDay' | 'payMonthOffset'>) =>
  `${settings.payMonthOffset === 1 ? '다음 달' : '그 달'} ${settings.payDay === 31 ? '말일' : `${settings.payDay}일`}`;

/** 마감 화면 급여 경고 한 줄 */
export function closingWarningMessage(w: ClosingPayrollWarning): string {
  const who = w.memberName ? `${w.memberName}님: ` : '';
  switch (w.code) {
    case 'WORKFORCE_SIZE_NOT_SET':
      return '사업장 규모(5인 이상 여부)를 골라야 급여를 확정하고 마감할 수 있어요.';
    case 'MISSING_CLOCK_OUT_ESTIMATED':
      return `${who}퇴근 누락 ${w.count ?? 0}건은 일정대로 추정해 확정돼요.`;
    case 'UNSCHEDULED_MISSING_CLOCK_OUT':
      return `${who}일정 외 근무의 퇴근 누락 ${w.count ?? 0}건은 0시간으로 확정돼요.`;
    case 'WAGE_NOT_SET':
      return `${who}시급이 정해지지 않은 근무가 있어 명세서를 만들지 않아요.`;
    case 'BELOW_MINIMUM_WAGE':
      return `${who}최저임금보다 낮은 시급이 있어요.`;
    default:
      return `${who}${w.code}`;
  }
}

/** 계산 방법 줄의 시간·배율·요율 칸 ("14시간 × 10,320원 × 0.5", 공제는 "154,800원 × 3%") */
export function lineFormula(line: PayLine): string {
  if (line.minutes !== null && line.hourlyWage !== null) {
    const base = `${minutesLabel(line.minutes)} × ${wonLabel(line.hourlyWage)}`;
    return line.multiplier !== null && line.multiplier !== 1 ? `${base} × ${line.multiplier}` : base;
  }
  if (line.base !== null && line.rate !== null) {
    return `${wonLabel(line.base)} × ${percentLabel(line.rate)}`;
  }
  return '';
}

/** 계산 방법 줄의 근거 칸: 계산 칸과 같은 말이면 비운다 (주휴 계산식·공제 기준처럼 더 알려 주는 줄만) */
export const lineNote = (line: PayLine) => (line.note.trim() === lineFormula(line) ? '' : line.note);

/** 0.0475 → "4.75%", 0.1 → "10%" */
export const percentLabel = (rate: number) => `${Number((rate * 100).toFixed(3))}%`;

/** 같은 항목 줄 금액 합 (명세서 항목 금액과 같아야 한다) */
export const sumLines = (lines: PayLine[], items: PayItem[]) =>
  lines.filter((l) => items.includes(l.item)).reduce((sum, l) => sum + l.amount, 0);

/** "2026-12-01" ~ "2026-12-31" → "2026년 12월 1일 ~ 12월 31일" */
export function periodLabel(start: string, end: string): string {
  const [y, m, d] = start.split('-').map(Number);
  const [, m2, d2] = end.split('-').map(Number);
  return `${y}년 ${m}월 ${d}일 ~ ${m2}월 ${d2}일`;
}

/**
 * 명세서 화면의 문서 제목 = PDF 기본 파일 이름: "임금명세서_김직원_2026-12".
 * 파일 이름에 쓸 수 없는 글자(\ / : * ? " < > |)는 빼고 공백은 _로
 */
export function statementFileTitle(s: { memberName: string; periodStart: string }): string {
  const name = s.memberName.replace(/[\\/:*?"<>|]/g, '').trim().replace(/\s+/g, '_');
  return `임금명세서_${name}_${s.periodStart.slice(0, 7)}`;
}

/** "2027-01-10" → "2027년 1월 10일" */
export function dateLabel(date: string): string {
  const [y, m, d] = date.split('-').map(Number);
  return `${y}년 ${m}월 ${d}일`;
}
