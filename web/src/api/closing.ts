import { apiRequest } from '@/api/client';
import type { AttendanceSource, CorrectionReason, WorkItem } from '@/api/attendance';
import type { RewardCounts } from '@/api/reward';
import type { MemberStatus, StoreRole } from '@/api/store';
import type { Swap } from '@/api/swap';

/** 활성 근태 마감 (달력 자물쇠 표시용). 월은 "YYYY-MM", 날짜는 "YYYY-MM-DD" (periodEnd 포함) */
export interface ClosedPeriod {
  yearMonth: string;
  periodStart: string;
  periodEnd: string;
  closedAt: string;
}

/** 마감 1건 (이력 한 줄). 취소되지 않았으면 cancelled* 는 null */
export interface ClosingRecord {
  closingId: number;
  closedByName: string;
  closedAt: string;
  cancelledByName: string | null;
  cancelledAt: string | null;
}

/** 직원별 근태 요약. 마감된 달이면 스냅샷, 아니면 지금 기준 미리보기 */
export interface MemberSummary {
  memberId: number;
  memberName: string;
  memberStatus: MemberStatus;
  scheduleCount: number;
  /** 출근일 수: 출퇴근 기록이 있는 귀속일 수 */
  workDayCount: number;
  workMinutes: number;
  lateCount: number;
  earlyLeaveCount: number;
  absentCount: number;
  missingClockOutCount: number;
  unscheduledCount: number;
  /** 이 달 확정(TAKEN) 대타 중 원래 담당자였던 건수 */
  swapSentCount: number;
  /** 받은 대타 건수 */
  swapTakenCount: number;
  /** 받은 대타 중 퇴근까지 마친 건수 (보상 기준) */
  swapCoveredCount: number;
}

/** NOT_ENDED: 이번 달·미래 달, OPEN: 끝났지만 마감 전, CLOSED: 마감됨 */
export type ClosingStatus = 'NOT_ENDED' | 'OPEN' | 'CLOSED';

export interface ClosingMonth {
  yearMonth: string;
  periodStart: string;
  periodEnd: string;
  status: ClosingStatus;
  closing: ClosingRecord | null;
  summaries: MemberSummary[];
  /** 마감을 막는 근무: 출근 전인데 일정이 안 끝났거나 근무 중 */
  blockers: WorkItem[];
  history: ClosingRecord[];
  closable: boolean;
  /** 마감됐고 보상이 한 건도 지급되지 않았을 때 */
  cancelable: boolean;
  /** 마감된 달의 보상 후보 수 (그 외 null) */
  rewards: RewardCounts | null;
  /** 수정된 기록 (마감 전 달만, 마감된 달은 빈 목록) */
  corrections: CorrectedRecord[];
  /** 원래 귀속일이나 새 귀속일이 이 달인 승인 대기 요청 수. 1 이상이면 마감할 수 없다 */
  pendingCorrectionCount: number;
  /** 근무 시작일이 이 달인 확정(TAKEN)·되돌린(REVERTED) 대타 내역, 근무 시작순 */
  swaps: Swap[];
  /** 마감하면 확정될 급여의 경고 (끝난 달의 마감 전, 사장님에게만). blocking이 있으면 마감할 수 없다 */
  payrollWarnings: ClosingPayrollWarning[];
}

/**
 * 마감 화면 급여 경고. code: WORKFORCE_SIZE_NOT_SET(매장 단위, blocking), MISSING_CLOCK_OUT_ESTIMATED·
 * UNSCHEDULED_MISSING_CLOCK_OUT(count = 건수), WAGE_NOT_SET(명세서 생략), BELOW_MINIMUM_WAGE
 */
export interface ClosingPayrollWarning {
  code: string;
  memberId: number | null;
  memberName: string | null;
  count: number | null;
  blocking: boolean;
}

/** 마감 화면 "수정한 기록" 한 줄. 사유·수정한 사람은 마지막 반영 기준 */
export interface CorrectedRecord {
  attendanceId: number;
  memberId: number;
  memberName: string;
  scheduleId: number | null;
  scheduledStartAt: string | null;
  scheduledEndAt: string | null;
  attributedDate: string;
  source: AttendanceSource;
  originalClockInAt: string | null;
  originalClockOutAt: string | null;
  clockInAt: string;
  clockOutAt: string | null;
  reasonCode: CorrectionReason | null;
  reasonText: string | null;
  correctedByName: string | null;
  correctedByRole: StoreRole | null;
  correctedAt: string | null;
}

const closingsPath = (storeId: number) => `/api/v1/stores/${storeId}/attendance-closings`;

export const getClosedPeriods = (storeId: number, year: number) =>
  apiRequest<ClosedPeriod[]>(`${closingsPath(storeId)}?year=${year}`);

/** from ~ to 날짜와 겹치는 해의 활성 마감 (연말·연초에 걸친 주·달력은 두 해를 부른다) */
export const getClosedPeriodsBetween = async (storeId: number, from: string, to: string) => {
  const first = Number(from.slice(0, 4));
  const last = Number(to.slice(0, 4));
  const years = Array.from({ length: last - first + 1 }, (_, i) => first + i);
  return (await Promise.all(years.map((y) => getClosedPeriods(storeId, y)))).flat();
};

export const getClosingMonth = (storeId: number, yearMonth: string) =>
  apiRequest<ClosingMonth>(`${closingsPath(storeId)}/${yearMonth}`);

export const closeMonth = (storeId: number, yearMonth: string) =>
  apiRequest<ClosingMonth>(closingsPath(storeId), { method: 'POST', body: { yearMonth } });

export const cancelClosing = (storeId: number, yearMonth: string) =>
  apiRequest<ClosingMonth>(`${closingsPath(storeId)}/${yearMonth}/cancel`, { method: 'POST' });
