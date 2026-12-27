import { apiRequest } from '@/api/client';
import type { MemberStatus, StoreType } from '@/api/store';

// 금액은 원 단위 정수, 시간은 분. 서버 payroll 도메인 응답과 같은 모양

export type WorkforceSize = 'UNDER_FIVE' | 'FIVE_OR_MORE';
export type DeductionType = 'NONE' | 'BUSINESS_INCOME' | 'SOCIAL_INSURANCE';
export type DayOfWeek = 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';
export type PayItem =
  | 'BASE' | 'WEEKLY_HOLIDAY' | 'OVERTIME' | 'NIGHT' | 'HOLIDAY' | 'HOLIDAY_OVER8'
  | 'INCOME_TAX' | 'LOCAL_INCOME_TAX' | 'NATIONAL_PENSION' | 'HEALTH_INSURANCE' | 'LONG_TERM_CARE' | 'EMPLOYMENT_INSURANCE';
export type PayrollWarning =
  | 'WAGE_NOT_SET' | 'BELOW_MINIMUM_WAGE' | 'MINIMUM_WAGE_UNKNOWN' | 'WORKFORCE_SIZE_NOT_SET'
  | 'MISSING_CLOCK_OUT_ESTIMATED' | 'UNSCHEDULED_MISSING_CLOCK_OUT' | 'WEEKLY_HOLIDAY_PENDING' | 'OVER_52_HOURS'
  | 'INSURANCE_UNDER_60_HOURS' | 'INSURANCE_RATES_UNKNOWN';
export type ExcludedItem = 'PUBLIC_HOLIDAY_PAID_LEAVE' | 'PART_TIME_OVERTIME_PREMIUM';

/** 매장 급여 설정. workforceSize가 null이면 아직 안 고름. payMonthOffset 0 = 그 달, 1 = 다음 달 */
export interface PaySettings {
  workforceSize: WorkforceSize | null;
  payrollVisibleToEmployees: boolean;
  payDay: number;
  payMonthOffset: number;
}

export interface PaySettingsRequest {
  workforceSize: WorkforceSize;
  payrollVisibleToEmployees: boolean;
  payDay: number;
  payMonthOffset: number;
}

/** 시급 이력 한 행. memberId null = 매장 기본, hourlyWage null = 이 날부터 매장 기본을 따름 */
export interface HourlyWage {
  wageId: number;
  memberId: number | null;
  hourlyWage: number | null;
  effectiveFrom: string;
  createdByName: string;
  createdAt: string;
  /** 마감된 기간에 영향이 없어 바꾸거나 지울 수 있다 */
  editable: boolean;
  minimumWage: number | null;
  belowMinimumWage: boolean;
}

export interface PayProfile {
  memberId: number;
  deductionType: DeductionType;
  weeklyHoliday: DayOfWeek | null;
}

/** 계산 근거 한 줄. 지급은 minutes·hourlyWage·multiplier, 공제는 base·rate */
export interface PayLine {
  item: PayItem;
  minutes: number | null;
  hourlyWage: number | null;
  multiplier: number | null;
  base: number | null;
  rate: number | null;
  amount: number;
  note: string;
}

export interface PayAmounts {
  basePay: number;
  weeklyHolidayPay: number;
  overtimePay: number;
  nightPay: number;
  holidayPay: number;
  grossPay: number;
  incomeTax: number;
  localIncomeTax: number;
  nationalPension: number;
  healthInsurance: number;
  longTermCare: number;
  employmentInsurance: number;
  totalDeduction: number;
  netPay: number;
}

/** 직원 한 명의 이번 달 예상 급여 (저장하지 않는 미리보기). amounts null = 시급 없는 날의 근무가 있다 */
export interface PayrollRow {
  memberId: number;
  memberName: string;
  memberStatus: MemberStatus;
  deductionType: DeductionType;
  workMinutes: number;
  estimatedMinutes: number;
  overtimeMinutes: number;
  nightMinutes: number;
  holidayMinutes: number;
  holidayOver8Minutes: number;
  weeklyHolidayMinutes: number;
  estimated: boolean;
  amounts: PayAmounts | null;
  lines: PayLine[];
  warnings: PayrollWarning[];
  excludedItems: ExcludedItem[];
}

export interface PayrollMonth {
  month: string;
  workforceSize: WorkforceSize | null;
  insuranceRatesProvisional: boolean;
  totals: { grossPay: number; totalDeduction: number; netPay: number; membersWithoutWage: number };
  rows: PayrollRow[];
}

/** 사장님 명세서 목록·본인 명세서 목록 한 행. cancelled: 마감이 취소된 명세서 (사장님에게만 보임) */
export interface PayStatementSummary {
  statementId: number;
  closingId: number;
  memberId: number;
  memberName: string;
  payDate: string;
  issuedAt: string;
  grossPay: number;
  totalDeduction: number;
  netPay: number;
  estimated: boolean;
  cancelled: boolean;
}

/** 임금명세서 (근로기준법 제48조 제2항, 시행령 제27조의2) */
export interface PayStatement {
  statementId: number;
  storeName: string;
  /** 사원번호 (생년월일 대신) */
  employeeNumber: number;
  memberName: string;
  periodStart: string;
  periodEnd: string;
  payDate: string;
  issuedAt: string;
  cancelled: boolean;
  workforceSize: WorkforceSize;
  deductionType: DeductionType;
  hours: {
    workMinutes: number;
    estimatedMinutes: number;
    overtimeMinutes: number;
    nightMinutes: number;
    holidayMinutes: number;
    holidayOver8Minutes: number;
    weeklyHolidayMinutes: number;
  };
  payItems: { basePay: number; weeklyHolidayPay: number; overtimePay: number; nightPay: number; holidayPay: number };
  grossPay: number;
  deductions: {
    incomeTax: number;
    localIncomeTax: number;
    nationalPension: number;
    healthInsurance: number;
    longTermCare: number;
    employmentInsurance: number;
  };
  totalDeduction: number;
  netPay: number;
  estimated: boolean;
  insuranceRatesProvisional: boolean;
  excludedItems: ExcludedItem[];
  lines: PayLine[];
}

/** 퇴사한 매장 중 본인 명세서가 있는 곳 */
export interface FormerStore {
  storeId: number;
  name: string;
  /** 화면 용어(매장/학원)용 */
  type: StoreType;
  statementCount: number;
}

const storePath = (storeId: number) => `/api/v1/stores/${storeId}`;

export const getPaySettings = (storeId: number) => apiRequest<PaySettings>(`${storePath(storeId)}/pay-settings`);

export const changePaySettings = (storeId: number, request: PaySettingsRequest) =>
  apiRequest<PaySettings>(`${storePath(storeId)}/pay-settings`, { method: 'PUT', body: request });

/** memberId가 없으면 매장 기본 시급 이력 (최신 적용일 먼저) */
export const getHourlyWages = (storeId: number, memberId?: number) =>
  apiRequest<HourlyWage[]>(`${storePath(storeId)}/hourly-wages${memberId === undefined ? '' : `?memberId=${memberId}`}`);

export const createHourlyWage = (storeId: number, request: {
  memberId: number | null;
  hourlyWage: number | null;
  effectiveFrom: string;
}) => apiRequest<HourlyWage>(`${storePath(storeId)}/hourly-wages`, { method: 'POST', body: request });

export const deleteHourlyWage = (storeId: number, wageId: number) =>
  apiRequest<void>(`${storePath(storeId)}/hourly-wages/${wageId}`, { method: 'DELETE' });

export const getPayProfile = (storeId: number, memberId: number) =>
  apiRequest<PayProfile>(`${storePath(storeId)}/members/${memberId}/pay-profile`);

export const changePayProfile = (storeId: number, memberId: number,
  request: { deductionType: DeductionType; weeklyHoliday: DayOfWeek | null }) =>
  apiRequest<PayProfile>(`${storePath(storeId)}/members/${memberId}/pay-profile`, { method: 'PUT', body: request });

export const getPayrollMonth = (storeId: number, month: string) =>
  apiRequest<PayrollMonth>(`${storePath(storeId)}/payroll?month=${month}`);

export const getMyPayroll = (storeId: number, month: string) =>
  apiRequest<PayrollRow>(`${storePath(storeId)}/payroll/me?month=${month}`);

export const getStoreStatements = (storeId: number, month: string) =>
  apiRequest<PayStatementSummary[]>(`${storePath(storeId)}/payroll/statements?month=${month}`);

/** 본인 명세서 전부 (퇴사한 매장도) */
export const getMyStatements = (storeId: number) =>
  apiRequest<PayStatementSummary[]>(`${storePath(storeId)}/payroll/statements/mine`);

export const getStatement = (storeId: number, statementId: number) =>
  apiRequest<PayStatement>(`${storePath(storeId)}/payroll/statements/${statementId}`);

export const getFormerStores = () => apiRequest<FormerStore[]>('/api/v1/me/former-stores');
