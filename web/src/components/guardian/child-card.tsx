import { Link } from 'react-router';
import { ChevronRight } from 'lucide-react';
import type { GuardianChild } from '@/api/guardian';
import { canOpenChild, childStatusLabel, todayLabel } from '@/lib/guardian';

// 자녀 카드: 학원·이름·오늘·포인트. 동의를 철회한 자녀는 상태·파기 예정일만 보이고 상세로 가지 않는다
export function ChildCard({ child }: { child: GuardianChild }) {
  const status = childStatusLabel(child);
  const body = (
    <>
      <div className="flex min-w-0 flex-1 flex-col gap-1">
        <p className="text-sm text-muted-foreground">{child.academyName}</p>
        <p className="text-lg font-semibold">{child.name}</p>
        {status && <p className="text-sm text-amber-700 dark:text-amber-300" data-testid="child-status">{status}</p>}
        {child.status === 'ACTIVE' && <p className="text-sm" data-testid="child-today">{todayLabel(child.today)}</p>}
        {child.pointBalance !== null && (
          <p className="text-sm text-muted-foreground">포인트 <span className="font-medium text-foreground tabular-nums">
            {child.pointBalance.toLocaleString()}</span>점</p>
        )}
      </div>
      {canOpenChild(child) && <ChevronRight className="h-5 w-5 shrink-0 text-muted-foreground" aria-hidden="true" />}
    </>
  );
  const cardClass = 'flex items-center gap-3 rounded-3xl border border-border bg-card p-4';
  return canOpenChild(child)
    ? <Link to={`/guardian/children/${child.studentId}`} data-testid="child-card" className={`${cardClass} hover:bg-foreground/5`}>{body}</Link>
    : <div data-testid="child-card" className={cardClass}>{body}</div>;
}
