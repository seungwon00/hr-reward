import type { ReactNode } from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { buttonStyles } from '@/components/ui/button-styles';

export interface CalendarView<K extends string> {
  key: K;
  label: string;
}

/**
 * 달력 머리 한 줄 (표시 전용): 큰 제목 + [◀][오늘][▶] + 보기 전환(넘겨준 보기가 2개 이상일 때만) + 주요 버튼 자리.
 * 좁은 화면에서는 줄을 넘겨 카드 안에 들어오고, 버튼 글자는 꺾지 않는다. 권한·데이터는 부르는 쪽이 정한다
 */
export function CalendarHeader<K extends string>({
  title, prevLabel, nextLabel, todayLabel, onPrev, onNext, onToday, showToday = true,
  views, view, onViewChange, viewsLabel = '보기', extra, actions, testId,
}: {
  /** 예: "2026년 12월", "12/21 ~ 12/27" */
  title: ReactNode;
  prevLabel: string;
  nextLabel: string;
  /** 예: "이번 주", "이번 달" */
  todayLabel: string;
  onPrev: () => void;
  onNext: () => void;
  onToday: () => void;
  showToday?: boolean;
  views?: readonly CalendarView<K>[];
  view?: K;
  onViewChange?: (key: K) => void;
  viewsLabel?: string;
  /** 오른쪽 보조 정보 (예: 이 달 요약, 보기 크기) */
  extra?: ReactNode;
  /** 오른쪽 끝 버튼들 (주요 버튼은 buttonStyles.primary, 권한 있는 역할만 넘긴다) */
  actions?: ReactNode;
  testId?: string;
}) {
  return (
    <div data-testid={testId} className="flex min-w-0 flex-col gap-3 lg:flex-row lg:flex-wrap lg:items-center lg:justify-between">
      <div className="flex min-w-0 flex-wrap items-center gap-x-4 gap-y-2">
        <h2 data-testid="calendar-title" className="whitespace-nowrap text-xl font-semibold tabular-nums sm:text-2xl">{title}</h2>
        <div data-testid="calendar-nav" className="flex flex-wrap items-center gap-2">
          <button type="button" aria-label={prevLabel} className={`${buttonStyles.secondary} px-2.5`} onClick={onPrev}>
            <ChevronLeft className="h-4 w-4" />
          </button>
          {showToday && (
            <button type="button" className={`${buttonStyles.secondary} whitespace-nowrap`} onClick={onToday}>{todayLabel}</button>
          )}
          <button type="button" aria-label={nextLabel} className={`${buttonStyles.secondary} px-2.5`} onClick={onNext}>
            <ChevronRight className="h-4 w-4" />
          </button>
        </div>
      </div>
      <div data-testid="calendar-actions" className="flex min-w-0 flex-wrap items-center gap-2">
        {extra}
        {views && views.length > 1 && view && onViewChange && (
          <div role="group" aria-label={viewsLabel} className="flex gap-0.5 rounded-2xl border border-border p-0.5">
            {views.map((v) => (
              <button key={v.key} type="button" aria-pressed={view === v.key} data-view={v.key} onClick={() => onViewChange(v.key)}
                className={`whitespace-nowrap rounded-xl px-3 py-1.5 text-sm font-medium transition-colors ${
                  view === v.key ? 'bg-foreground/10 text-foreground' : 'text-muted-foreground hover:text-foreground'
                }`}>
                {v.label}
              </button>
            ))}
          </div>
        )}
        {actions}
      </div>
    </div>
  );
}
