import type { WorkItem, WorkStatus } from '@/api/attendance';
import { STATUS_LABEL } from '@/lib/attendance';

// 근무 상태·지각·조퇴·일정 외 배지 (근무 화면과 출퇴근 현황이 함께 쓴다)

const STATUS_STYLE: Record<WorkStatus, string> = {
  BEFORE_WORK: 'bg-foreground/5 text-muted-foreground',
  WORKING: 'bg-violet-500/10 text-violet-600',
  COMPLETED: 'bg-emerald-500/10 text-emerald-600',
  MISSING_CLOCK_OUT: 'bg-amber-500/10 text-amber-600',
  ABSENT: 'bg-destructive/10 text-destructive',
};

const Badge = ({ className, children }: { className: string; children: React.ReactNode }) => (
  <span className={`whitespace-nowrap rounded-full px-2 py-0.5 text-xs font-medium ${className}`}>{children}</span>
);

export const StatusBadge = ({ status }: { status: WorkStatus }) => (
  <Badge className={STATUS_STYLE[status]}>{STATUS_LABEL[status]}</Badge>
);

/** 지각·조퇴·일정 외 근무·수정됨·승인 대기 표시. 해당 사항이 없으면 아무것도 그리지 않는다 */
export function FlagBadges({ item }: { item: WorkItem }) {
  return (
    <>
      {item.late && <Badge className="bg-amber-500/10 text-amber-700 dark:text-amber-400">지각</Badge>}
      {item.earlyLeave && <Badge className="bg-amber-500/10 text-amber-700 dark:text-amber-400">조퇴</Badge>}
      {item.unscheduled && <Badge className="bg-sky-500/10 text-sky-700 dark:text-sky-400">일정 외</Badge>}
      {item.corrected && <Badge className="bg-violet-500/10 text-violet-700 dark:text-violet-300">수정됨</Badge>}
      {item.pendingRequest && <Badge className="bg-amber-500/15 text-amber-800 dark:text-amber-300">승인 대기</Badge>}
    </>
  );
}
