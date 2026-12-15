import { CheckCircle2, Lock, LogIn } from 'lucide-react';
import type { WorkItem } from '@/api/attendance';
import type { Coupon } from '@/api/coupon';
import type { RewardProgress } from '@/api/reward';
import type { StoreType } from '@/api/store';
import { RewardProgressItem } from '@/components/attendance/reward-progress-card';
import { FlagBadges, StatusBadge } from '@/components/attendance/work-badges';
import { CouponGroupCard } from '@/components/coupon/my-coupons';
import { RoleBadge } from '@/components/ui/app-shell';
import { groupCoupons } from '@/lib/coupon';
import { conditionLabel, couponLabel, RULE_TYPE_LABEL } from '@/lib/reward';
import { breakLabel, hoursLabel, isWeeklyHolidayAllowanceEligible, legalMinimumBreakMinutes } from '@/lib/schedule';
import { useOrgTerms } from '@/lib/useOrgTerms';

// 랜딩의 화면 미리보기. 이미지 대신 실제 화면의 컴포넌트·문구 함수를 예시 데이터로 그린다.
// 사람·매장 이름은 모두 예시다. 업종 탭(매장/학원)에 따라 시간대·보상 예시가 바뀐다 (useOrgTerms().type)

/**
 * 미리보기 틀. 안의 버튼은 눌리지 않게(inert) 하고, 화면 읽기 프로그램에는 설명 한 줄만 읽힌다
 */
export function PreviewFrame({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <figure className="relative rounded-3xl border border-border bg-background/80 p-4 shadow-xl shadow-violet-500/5 backdrop-blur sm:p-5">
      <figcaption className="sr-only">{label} (예시 화면)</figcaption>
      <div inert aria-hidden className="select-none">
        {children}
      </div>
      <span className="absolute -top-2.5 right-4 rounded-full bg-foreground px-2 py-0.5 text-[10px] font-medium text-background">예시 화면</span>
    </figure>
  );
}

// --- 근무표: 주 합계와 주휴 대상 표시 ---

const SHIFT = { start: '09:00', end: '18:00', minutes: 9 * 60 };
const SHORT_SHIFT = { start: '18:00', end: '22:00', minutes: 4 * 60 };
// 학원: 오후·저녁 수업
const CLASS_SHIFT = { start: '14:00', end: '22:00', minutes: 8 * 60 };
const SHORT_CLASS_SHIFT = { start: '17:00', end: '21:00', minutes: 4 * 60 };
const WEEK = ['월', '화', '수', '목', '금'];
const SCHEDULE_ROWS: Record<StoreType, { name: string; shifts: (typeof SHIFT | null)[] }[]> = {
  STORE: [
    { name: '김민지', shifts: [SHIFT, SHIFT, null, SHIFT, SHIFT] },
    { name: '이준호', shifts: [SHORT_SHIFT, null, SHORT_SHIFT, SHORT_SHIFT, null] },
  ],
  ACADEMY: [
    { name: '김민지', shifts: [CLASS_SHIFT, CLASS_SHIFT, null, CLASS_SHIFT, CLASS_SHIFT] },
    { name: '이준호', shifts: [SHORT_CLASS_SHIFT, null, SHORT_CLASS_SHIFT, SHORT_CLASS_SHIFT, null] },
  ],
};

export function SchedulePreview() {
  const terms = useOrgTerms();
  return (
    <PreviewFrame label="주간 근무표">
      <table className="w-full table-fixed text-xs">
        <thead>
          <tr className="text-muted-foreground">
            <th className="w-16 pb-2 text-left font-medium">{terms.member}</th>
            {WEEK.map((d) => <th key={d} className="pb-2 font-medium">{d}</th>)}
            <th className="w-20 pb-2 text-left font-medium">합계</th>
          </tr>
        </thead>
        <tbody>
          {SCHEDULE_ROWS[terms.type].map((row) => {
            const weekly = row.shifts.reduce((sum, s) => sum + (s ? s.minutes - legalMinimumBreakMinutes(s.minutes) : 0), 0);
            return (
              <tr key={row.name} className="border-t border-border">
                <td className="py-2 font-medium">{row.name}</td>
                {row.shifts.map((s, i) => (
                  <td key={WEEK[i]} className="p-0.5 py-2">
                    {s ? (
                      <div className="flex h-11 flex-col justify-center overflow-hidden rounded-lg bg-violet-500/10 px-1 text-center font-medium leading-tight tabular-nums text-violet-700 dark:text-violet-300">
                        {/* 좁은 화면에서는 칸이 작아 시작 시각만 짧게 */}
                        <span className="whitespace-nowrap text-[11px] tracking-tighter sm:hidden">{Number(s.start.slice(0, 2))}시</span>
                        <span className="hidden truncate text-xs sm:inline">{s.start}</span>
                        <span className="hidden truncate text-[10px] font-normal text-violet-500 sm:inline">{breakLabel(legalMinimumBreakMinutes(s.minutes)) || '휴게 없음'}</span>
                      </div>
                    ) : <div className="h-11 rounded-lg border border-dashed border-border" />}
                  </td>
                ))}
                <td className="py-2 pl-1">
                  <div className="flex flex-col items-start gap-1">
                    <span className="font-medium tabular-nums">{hoursLabel(weekly)}</span>
                    {isWeeklyHolidayAllowanceEligible(weekly) && (
                      <span className="whitespace-nowrap rounded-full bg-emerald-500/10 px-1.5 py-0.5 text-[10px] font-medium text-emerald-600">주휴 대상</span>
                    )}
                  </div>
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </PreviewFrame>
  );
}

// --- 출퇴근: 지각·조퇴 자동 판정 ---

const workItem = (overrides: Partial<WorkItem>): WorkItem => ({
  scheduleId: 1, attendanceId: 1, memberId: 1, memberName: '', scheduledStartAt: null, scheduledEndAt: null,
  breakMinutes: 60, clockInAt: null, clockOutAt: null, status: 'COMPLETED', late: false, earlyLeave: false,
  unscheduled: false, workMinutes: null, originalClockInAt: null, originalClockOutAt: null, source: null,
  corrected: false, managerReviewed: false, pendingRequest: null, ...overrides,
});

const TODAY_ITEMS: Record<StoreType, { item: WorkItem; time: string }[]> = {
  STORE: [
    { item: workItem({ memberName: '김민지', status: 'COMPLETED' }), time: '08:56 출근 · 18:02 퇴근' },
    { item: workItem({ memberName: '이준호', status: 'WORKING', late: true }), time: '18:12 출근' },
    { item: workItem({ memberName: '박서연', status: 'COMPLETED', earlyLeave: true }), time: '09:01 출근 · 16:40 퇴근' },
    { item: workItem({ memberName: '최우진', status: 'BEFORE_WORK', attendanceId: null }), time: '일정 22:00 시작' },
  ],
  ACADEMY: [
    { item: workItem({ memberName: '김민지', status: 'COMPLETED' }), time: '13:52 출근 · 18:05 퇴근' },
    { item: workItem({ memberName: '이준호', status: 'WORKING', late: true }), time: '17:12 출근' },
    { item: workItem({ memberName: '박서연', status: 'COMPLETED', earlyLeave: true }), time: '14:01 출근 · 17:20 퇴근' },
    { item: workItem({ memberName: '최우진', status: 'BEFORE_WORK', attendanceId: null }), time: '일정 19:00 시작' },
  ],
};

export function AttendancePreview() {
  const terms = useOrgTerms();
  return (
    <PreviewFrame label="오늘 출퇴근 현황">
      <p className="mb-2 text-sm font-semibold">오늘 출퇴근 현황</p>
      <ul className="divide-y divide-border text-sm">
        {TODAY_ITEMS[terms.type].map(({ item, time }) => (
          <li key={item.memberName} className="flex flex-wrap items-center gap-2 py-2.5">
            <span className="w-14 font-medium">{item.memberName}</span>
            <StatusBadge status={item.status} />
            <FlagBadges item={item} />
            <span className="ml-auto text-xs tabular-nums text-muted-foreground">{time}</span>
          </li>
        ))}
      </ul>
    </PreviewFrame>
  );
}

// --- 근태 마감 ---

const CLOSING_ROWS = [
  { name: '김민지', days: 20, minutes: 160 * 60, late: 0, absent: 0 },
  { name: '이준호', days: 13, minutes: 52 * 60, late: 1, absent: 0 },
  { name: '박서연', days: 18, minutes: 144 * 60, late: 0, absent: 1 },
];

export function ClosingPreview() {
  const terms = useOrgTerms();
  return (
    <PreviewFrame label="월 근태 마감">
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <p className="text-sm font-semibold">11월 근태</p>
        <span className="flex items-center gap-1 rounded-full bg-violet-500/10 px-2.5 py-0.5 text-xs font-medium text-violet-700 dark:text-violet-300">
          <Lock className="h-3 w-3" /> 마감 완료
        </span>
      </div>
      <table className="w-full text-xs">
        <thead>
          <tr className="text-left text-muted-foreground">
            <th className="pb-2 font-medium">{terms.member}</th>
            <th className="pb-2 font-medium">근무일</th>
            <th className="pb-2 font-medium">실근무</th>
            <th className="pb-2 font-medium">지각</th>
            <th className="pb-2 font-medium">결근</th>
          </tr>
        </thead>
        <tbody className="tabular-nums">
          {CLOSING_ROWS.map((r) => (
            <tr key={r.name} className="border-t border-border">
              <td className="py-2 font-medium">{r.name}</td>
              <td className="py-2">{r.days}일</td>
              <td className="py-2">{hoursLabel(r.minutes)}</td>
              <td className={`py-2 ${r.late ? 'text-amber-600' : ''}`}>{r.late}</td>
              <td className={`py-2 ${r.absent ? 'text-destructive' : ''}`}>{r.absent}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <p className="mt-3 text-xs text-muted-foreground">마감한 기간의 근무는 바뀌지 않아요.</p>
    </PreviewFrame>
  );
}

// --- 강사 급여 (학원 탭): 실근무 × 시급, 공제 방식 ---

const PAYROLL_ROWS = [
  { name: '김민지', minutes: 140 * 60, wage: 12000, deduction: '4대보험' },
  { name: '이준호', minutes: 64 * 60, wage: 15000, deduction: '3.3%' },
];

export function PayrollPreview() {
  const terms = useOrgTerms();
  return (
    <PreviewFrame label="이번 달 예상 급여">
      <p className="mb-3 text-sm font-semibold">12월 예상 급여</p>
      <table className="w-full text-xs">
        <thead>
          <tr className="text-left text-muted-foreground">
            <th className="pb-2 font-medium">{terms.member}</th>
            <th className="pb-2 font-medium">실근무</th>
            <th className="pb-2 font-medium">시급</th>
            <th className="pb-2 font-medium">공제</th>
            <th className="pb-2 text-right font-medium">기본급</th>
          </tr>
        </thead>
        <tbody className="tabular-nums">
          {PAYROLL_ROWS.map((r) => (
            <tr key={r.name} className="border-t border-border">
              <td className="py-2 font-medium">{r.name}</td>
              <td className="py-2">{hoursLabel(r.minutes)}</td>
              <td className="py-2">{r.wage.toLocaleString('ko-KR')}원</td>
              <td className="py-2">{r.deduction}</td>
              <td className="py-2 text-right">{((r.minutes / 60) * r.wage).toLocaleString('ko-KR')}원</td>
            </tr>
          ))}
        </tbody>
      </table>
      <p className="mt-3 text-xs text-muted-foreground">주휴·야간·연장 가산은 근태 기록으로 따로 계산해요.</p>
    </PreviewFrame>
  );
}

// --- 보상 쿠폰: 규칙과 마감 후 대상자 ---

const RULES = [
  { type: 'PERFECT_ATTENDANCE' as const, name: '개근 보상', minScheduleCount: 12, minWorkHours: null, coupon: '음료 1잔 무료', quantity: 2 },
  { type: 'WORK_HOURS' as const, name: '누적 근무 보상', minScheduleCount: null, minWorkHours: 80, coupon: '식사 1회 제공', quantity: 1 },
];

const CANDIDATES = [
  { name: '김민지', rule: '개근 보상' },
  { name: '김민지', rule: '누적 근무 보상' },
  { name: '박서연', rule: '누적 근무 보상' },
];

export function RewardPreview() {
  return (
    <PreviewFrame label="보상 규칙과 마감 보상 검토">
      <div className="grid gap-2 sm:grid-cols-2">
        {RULES.map((r) => (
          <div key={r.name} className="flex flex-col gap-1 rounded-2xl border border-border p-3">
            <p className="text-sm font-semibold">{r.name}</p>
            <p className="text-xs text-muted-foreground">{RULE_TYPE_LABEL[r.type]} · {conditionLabel(r)}</p>
            <p className="text-xs">지급: <span className="font-medium">{couponLabel(r.coupon, r.quantity)}</span></p>
          </div>
        ))}
      </div>
      <div className="mt-3 rounded-2xl bg-foreground/5 p-3">
        <p className="mb-2 text-xs font-medium text-muted-foreground">11월 마감 보상 대상 3건</p>
        <ul className="flex flex-col gap-1.5 text-sm">
          {CANDIDATES.map((c) => (
            <li key={`${c.name}-${c.rule}`} className="flex items-center gap-2">
              <CheckCircle2 className="h-4 w-4 text-emerald-500" />
              <span className="font-medium">{c.name}</span>
              <span className="text-muted-foreground">{c.rule}</span>
            </li>
          ))}
        </ul>
        <div className="mt-3 flex justify-end">
          <span className="rounded-2xl bg-primary px-4 py-2 text-xs font-medium text-primary-foreground">승인하고 쿠폰 지급</span>
        </div>
      </div>
    </PreviewFrame>
  );
}

// --- 직원·강사 화면: 출퇴근 버튼 / 보상 진행 카드 / 쿠폰함 ---

export function ClockInPreview() {
  const terms = useOrgTerms();
  return (
    <PreviewFrame label="출근 버튼">
      <div className="flex flex-col gap-4">
        <div className="flex items-center justify-between gap-2">
          <p className="text-sm font-semibold">오늘 근무</p>
          <RoleBadge role="EMPLOYEE" />
        </div>
        <div>
          <p className="text-2xl font-light tracking-tight">출근 전</p>
          <p className="text-sm text-muted-foreground">
            {terms.type === 'ACADEMY' ? '오늘 일정 14:00–22:00 · 휴게 1시간' : '오늘 일정 09:00–18:00 · 휴게 1시간'}
          </p>
        </div>
        <span className="flex items-center justify-center gap-2 rounded-2xl bg-primary px-5 py-3 font-medium text-primary-foreground">
          <LogIn className="h-4 w-4" /> 출근하기
        </span>
      </div>
    </PreviewFrame>
  );
}

const progress = (overrides: Partial<RewardProgress>): RewardProgress => ({
  ruleId: 1, type: 'PERFECT_ATTENDANCE', name: '개근 보상', couponName: '음료 1잔 무료', quantity: 2,
  status: 'ON_TRACK', minScheduleCount: 12, scheduleCount: 16, remainingSchedules: 6, failureDate: null,
  failureKind: null, minWorkMinutes: null, workMinutes: null, remainingMinutes: null,
  minCoverCount: null, coverCount: null, remainingCovers: null, ...overrides,
});

const PROGRESS: Record<StoreType, RewardProgress[]> = {
  STORE: [
    progress({}),
    progress({
      ruleId: 2, type: 'WORK_HOURS', name: '누적 근무 보상', couponName: '식사 1회 제공', quantity: 1,
      minScheduleCount: null, scheduleCount: null, remainingSchedules: null,
      minWorkMinutes: 80 * 60, workMinutes: 68 * 60, remainingMinutes: 12 * 60,
    }),
  ],
  // 학원: 강사 대상 보상 (학생 보상은 따로, 준비 중)
  ACADEMY: [
    progress({ name: '개근 보상', couponName: '커피 1잔', quantity: 1 }),
    progress({
      ruleId: 2, type: 'WORK_HOURS', name: '수업 시간 보상', couponName: '도서 상품권 1만원', quantity: 1,
      minScheduleCount: null, scheduleCount: null, remainingSchedules: null,
      minWorkMinutes: 60 * 60, workMinutes: 52 * 60, remainingMinutes: 8 * 60,
    }),
  ],
};

export function RewardProgressPreview() {
  const terms = useOrgTerms();
  return (
    <PreviewFrame label="이번 달 보상 진행 상황">
      <p className="mb-3 text-sm font-semibold">이번 달 보상 진행 상황</p>
      <ul className="flex flex-col gap-3">
        {PROGRESS[terms.type].map((p) => <RewardProgressItem key={p.ruleId} progress={p} />)}
      </ul>
    </PreviewFrame>
  );
}

const coupon = (couponId: number, code: string, name: string, issuedByName: string): Coupon => ({
  couponId, memberId: 1, memberName: '김민지', studentId: null, studentName: null, templateId: 1, code, name, description: null,
  source: 'RULE', reason: '11월 개근 보상', status: 'AVAILABLE', issuedAt: '2026-12-01T10:00:00',
  expiresAt: '2026-12-31T00:00:00', lastValidDate: '2026-12-30', daysLeft: 26, issuedByName,
  usedAt: null, usedByName: null, cancelledAt: null, cancelledByName: null, cancelReason: null,
});

const COUPON_GROUPS: Record<StoreType, ReturnType<typeof groupCoupons>[number]> = {
  STORE: groupCoupons([
    coupon(1, 'A7K2M9Q4XZ', '음료 1잔 무료', '사장님'),
    coupon(2, 'B3N8P5R1WY', '음료 1잔 무료', '사장님'),
  ])[0],
  ACADEMY: groupCoupons([coupon(1, 'A7K2M9Q4XZ', '커피 1잔', '원장님')])[0],
};

export function CouponPreview() {
  const terms = useOrgTerms();
  return (
    <PreviewFrame label="내 쿠폰함">
      <p className="mb-3 text-sm font-semibold">내 쿠폰</p>
      <CouponGroupCard group={COUPON_GROUPS[terms.type]} onOpen={() => undefined} />
    </PreviewFrame>
  );
}
