import type { WorkItem } from '@/api/attendance';
import { FlagBadges, StatusBadge } from '@/components/attendance/work-badges';
import { clockTime, itemDate } from '@/lib/attendance';
import { dayLabel, hoursLabel, shiftLabel } from '@/lib/schedule';
import { useOrgTerms } from '@/lib/useOrgTerms';

// 근무 기록 표: 날짜 · 예정 · 실제 출퇴근 · 상태 · 실근무. 내 근무 기록과 직원별 기록이 함께 쓴다.
// actions를 주면 줄마다 관리 버튼 칸을 붙인다 (직원별 기록의 수정·추가·이력)
export function WorkRecordList({ items, showMember = false, emptyText, actions }: {
  items: WorkItem[];
  showMember?: boolean;
  emptyText: string;
  actions?: (item: WorkItem) => React.ReactNode;
}) {
  const terms = useOrgTerms();
  if (items.length === 0) return <p className="text-sm text-muted-foreground">{emptyText}</p>;
  // 최근 날짜가 위로
  const sorted = [...items].reverse();
  return (
    <div className="overflow-x-auto">
      <table className="w-full min-w-[40rem] border-collapse text-sm">
        <thead>
          <tr className="text-left text-muted-foreground">
            <th className="p-2 font-medium">날짜</th>
            {showMember && <th className="p-2 font-medium">{terms.member}</th>}
            <th className="p-2 font-medium">예정</th>
            <th className="p-2 font-medium">출근 ~ 퇴근</th>
            <th className="p-2 font-medium">상태</th>
            <th className="p-2 text-right font-medium">실근무</th>
            {actions && <th className="p-2 font-medium"><span className="sr-only">관리</span></th>}
          </tr>
        </thead>
        <tbody>
          {sorted.map((i) => (
            <tr key={`${i.scheduleId ?? 'u'}-${i.attendanceId ?? 'n'}`} data-testid="work-record"
              className="border-t border-border">
              <td className="whitespace-nowrap p-2">{dayLabel(itemDate(i))}</td>
              {showMember && <td className="whitespace-nowrap p-2 font-medium">{i.memberName}</td>}
              <td className="whitespace-nowrap p-2 tabular-nums text-muted-foreground">
                {i.scheduledStartAt && i.scheduledEndAt ? (
                  <>
                    {shiftLabel(i.scheduledStartAt, i.scheduledEndAt)}
                    {(i.breakMinutes ?? 0) > 0 && <span className="text-xs"> · 휴게 {hoursLabel(i.breakMinutes!)}</span>}
                  </>
                ) : '-'}
              </td>
              <td className="whitespace-nowrap p-2 tabular-nums">
                {i.clockInAt ? `${clockTime(i.clockInAt)} ~ ${i.clockOutAt ? clockTime(i.clockOutAt) : ''}` : '-'}
              </td>
              <td className="p-2">
                <span className="flex flex-wrap items-center gap-1">
                  <StatusBadge status={i.status} />
                  <FlagBadges item={i} />
                </span>
              </td>
              <td className="whitespace-nowrap p-2 text-right tabular-nums">
                {i.workMinutes !== null ? hoursLabel(i.workMinutes) : '-'}
              </td>
              {actions && <td className="whitespace-nowrap p-2 text-right">{actions(i)}</td>}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
