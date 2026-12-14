import { Link } from 'react-router';
import { FileText } from 'lucide-react';
import type { PayStatementSummary } from '@/api/payroll';
import { dateLabel, wonLabel } from '@/lib/payroll';

/**
 * 명세서 목록. showMember: 사장님 목록(직원 이름), 아니면 본인 목록(지급일 기준 달).
 * 취소된 마감의 명세서는 사장님에게만 오고 "취소됨"으로 보인다
 */
export function StatementList({ storeId, statements, showMember, emptyText }: {
  storeId: number;
  statements: PayStatementSummary[];
  showMember: boolean;
  emptyText: string;
}) {
  if (statements.length === 0) return <p className="text-sm text-muted-foreground">{emptyText}</p>;
  return (
    <ul className="divide-y divide-border">
      {statements.map((s) => (
        <li key={s.statementId} data-testid="statement-row">
          <Link to={`/stores/${storeId}/payroll/statements/${s.statementId}`}
            className="flex flex-wrap items-center gap-3 rounded-xl px-2 py-3 hover:bg-foreground/5">
            <FileText className="h-4 w-4 text-violet-500" />
            <span className="font-medium">{showMember ? s.memberName : `${dateLabel(s.payDate)} 지급`}</span>
            {showMember && <span className="text-sm text-muted-foreground">{dateLabel(s.payDate)} 지급</span>}
            {s.estimated && (
              <span className="rounded-full bg-amber-500/10 px-2 py-0.5 text-xs font-medium text-amber-700 dark:text-amber-400">추정 포함</span>
            )}
            {s.cancelled && (
              <span className="rounded-full bg-destructive/10 px-2 py-0.5 text-xs font-medium text-destructive">취소됨</span>
            )}
            <span className="ml-auto tabular-nums">
              실지급 <span className="font-semibold">{wonLabel(s.netPay)}</span>
            </span>
          </Link>
        </li>
      ))}
    </ul>
  );
}
