import { apiRequest } from '@/api/client';

export type RewardRuleType = 'PERFECT_ATTENDANCE' | 'WORK_HOURS' | 'SHIFT_COVER';

/** 월 보상 규칙. 바꾼 내용은 다음 마감부터 반영된다 */
export interface RewardRule {
  ruleId: number;
  type: RewardRuleType;
  name: string;
  /** 개근: 이번 달 일정 N회 이상 */
  minScheduleCount: number | null;
  /** 누적 근무: N시간 이상 */
  minWorkHours: number | null;
  /** 대타 N회: 받은 대타 근무를 퇴근까지 마친 횟수 N회 이상 */
  minCoverCount: number | null;
  couponTemplateId: number;
  couponName: string;
  quantity: number;
  active: boolean;
  /** 쿠폰 종류가 중지됐으면 false — 마감 때 계산되지 않는다 */
  couponActive: boolean;
}

export interface RewardRuleInput {
  type: RewardRuleType;
  name: string;
  minScheduleCount?: number;
  minWorkHours?: number;
  minCoverCount?: number;
  couponTemplateId: number;
  quantity: number;
}

export type RewardCandidateStatus = 'PENDING' | 'APPROVED' | 'EXCLUDED';

export interface RewardCandidate {
  candidateId: number;
  memberId: number;
  memberName: string;
  status: RewardCandidateStatus;
  /** 판정 근거: 마감 스냅샷 값 */
  scheduleCount: number;
  workDayCount: number;
  workMinutes: number;
  /** 받은 대타 근무를 퇴근까지 마친 횟수 */
  swapCoveredCount: number;
  /** 시스템 제외 사유 (퇴사) */
  excludeReason: string | null;
  decidedByName: string | null;
  decidedAt: string | null;
}

export interface RewardRuleGroup {
  ruleId: number;
  ruleType: RewardRuleType;
  ruleName: string;
  minScheduleCount: number | null;
  minWorkHours: number | null;
  minCoverCount: number | null;
  couponName: string;
  quantity: number;
  candidates: RewardCandidate[];
}

export interface RewardCounts {
  pending: number;
  approved: number;
  excluded: number;
}

export interface ClosingRewards {
  closingId: number;
  yearMonth: string;
  counts: RewardCounts;
  groups: RewardRuleGroup[];
  /** 켜져 있지만 쿠폰 종류가 중지돼 계산되지 않은 규칙 */
  skippedRules: { ruleId: number; ruleName: string; couponName: string }[];
}

export type FailureKind = 'ABSENT' | 'MISSING_CLOCK_OUT' | 'LATE' | 'EARLY_LEAVE';

/** 이번 달 보상 진행 상황 (실시간). 실제 지급은 마감 스냅샷으로 판단한다 */
export interface RewardProgress {
  ruleId: number;
  type: RewardRuleType;
  name: string;
  couponName: string;
  quantity: number;
  status: 'ON_TRACK' | 'ACHIEVED' | 'MISSED' | 'NOT_ELIGIBLE';
  minScheduleCount: number | null;
  scheduleCount: number | null;
  remainingSchedules: number | null;
  failureDate: string | null;
  failureKind: FailureKind | null;
  minWorkMinutes: number | null;
  workMinutes: number | null;
  remainingMinutes: number | null;
  /** 대타 N회: 목표, 지금까지 마친 횟수, 남은 횟수 */
  minCoverCount: number | null;
  coverCount: number | null;
  remainingCovers: number | null;
}

const storePath = (storeId: number) => `/api/v1/stores/${storeId}`;

export const getRewardRules = (storeId: number) => apiRequest<RewardRule[]>(`${storePath(storeId)}/reward-rules`);

export const createRewardRule = (storeId: number, input: RewardRuleInput) =>
  apiRequest<RewardRule>(`${storePath(storeId)}/reward-rules`, { method: 'POST', body: input });

export const updateRewardRule = (storeId: number, ruleId: number, input: RewardRuleInput) =>
  apiRequest<RewardRule>(`${storePath(storeId)}/reward-rules/${ruleId}`, { method: 'PUT', body: input });

export const setRewardRuleActive = (storeId: number, ruleId: number, active: boolean) =>
  apiRequest<RewardRule>(`${storePath(storeId)}/reward-rules/${ruleId}/${active ? 'activate' : 'deactivate'}`, {
    method: 'POST',
  });

export const getClosingRewards = (storeId: number, yearMonth: string) =>
  apiRequest<ClosingRewards>(`${storePath(storeId)}/attendance-closings/${yearMonth}/rewards`);

export const approveRewards = (storeId: number, yearMonth: string) =>
  apiRequest<ClosingRewards>(`${storePath(storeId)}/attendance-closings/${yearMonth}/rewards/approve`, { method: 'POST' });

export const setRewardCandidateExcluded = (storeId: number, candidateId: number, excluded: boolean) =>
  apiRequest<ClosingRewards>(`${storePath(storeId)}/reward-candidates/${candidateId}/${excluded ? 'exclude' : 'include'}`, {
    method: 'POST',
  });

export const getMyRewardProgress = (storeId: number) =>
  apiRequest<RewardProgress[]>(`${storePath(storeId)}/rewards/me/progress`);
