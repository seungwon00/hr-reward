import type { ReactNode } from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { buttonStyles } from '@/components/ui/button-styles';

export interface CalendarView<K extends string> {
  key: K;
  label: string;
}

/** 보기 전환 세그먼트 (aria-pressed 버튼 묶음). 달력 머리 왼쪽 칸, 또는 머리가 없는 보기(목록)에서 따로 쓴다 */
export function ViewSwitch<K extends string>({ views, view, onChange, label }: {
  views: readonly CalendarView<K>[];
  view: K;
  onChange: (key: K) => void;
  label: string;
}) {
  return (
    <div role="group" aria-label={label} className="flex w-fit gap-0.5 rounded-2xl border border-border p-0.5">
      {views.map((v) => (
        <button key={v.key} type="button" aria-pressed={view === v.key} data-view={v.key} onClick={() => onChange(v.key)}
          className={`whitespace-nowrap rounded-xl px-3 py-1.5 text-sm font-medium transition-colors ${
            view === v.key ? 'bg-foreground/10 text-foreground' : 'text-muted-foreground hover:text-foreground'
          }`}>
          {v.label}
        </button>
      ))}
    </div>
  );
}

/**
 * 달력 머리 (표시 전용).
 * - 데스크톱(md 이상): 3칸 그리드 [왼쪽 | 가운데 | 오른쪽] = grid-cols-[1fr_auto_1fr]라 양옆 폭이 달라도 제목이 정가운데.
 *   가운데: [◀] 제목 [▶] 한 덩어리 + 바로 아래 작은 "이번 주"(오늘) 버튼. 왼쪽: 보기 전환(1개 이하면 빈 칸 유지).
 *   오른쪽: 보조 정보·버튼(extra, actions). 비어 있어도 칸은 유지한다
 * - 모바일: 1줄 [◀] 제목 [▶], 2줄 "이번 주", 3줄 버튼들(나란히, 모자라면 줄 넘김). 보기 전환이 있으면 그 아래
 * 권한·데이터는 부르는 쪽이 정한다
 */
export function CalendarHeader<K extends string>({
  title, prevLabel, nextLabel, todayLabel, onPrev, onNext, onToday, showToday = true, prevDisabled = false, nextDisabled = false,
  views, view, onViewChange, viewsLabel = '보기', extra, actions, testId,
}: {
  /** 예: "2026년 12월", "12/21 ~ 12/27" */
  title: ReactNode;
  /** ◀ 이름 (예: "이전 주", "이전 달") */
  prevLabel: string;
  /** ▶ 이름 (예: "다음 주", "다음 달") */
  nextLabel: string;
  /** 예: "이번 주", "이번 달" */
  todayLabel: string;
  onPrev: () => void;
  onNext: () => void;
  onToday: () => void;
  showToday?: boolean;
  /** ◀를 막는다 (예: 지난 시간표 데이터가 없는 학원 시간표의 이번 주) */
  prevDisabled?: boolean;
  /** ▶를 막는다 (예: 공휴일 데이터가 있는 마지막 해의 연간 달력) */
  nextDisabled?: boolean;
  views?: readonly CalendarView<K>[];
  view?: K;
  onViewChange?: (key: K) => void;
  viewsLabel?: string;
  /** 오른쪽 보조 정보 (예: 이 달 요약, 보기 크기) */
  extra?: ReactNode;
  /** 오른쪽 끝 버튼들 (보조 → 주요 순서, 권한 있는 역할만 넘긴다) */
  actions?: ReactNode;
  testId?: string;
}) {
  const hasViews = Boolean(views && views.length > 1 && view && onViewChange);
  return (
    <div data-testid={testId} className="grid grid-cols-1 items-start gap-3 md:grid-cols-[1fr_auto_1fr]">
      {/* 왼쪽: 보기 전환. 없어도 데스크톱에서는 칸을 남겨 가운데가 흔들리지 않게 */}
      <div data-testid="calendar-left" className={`order-3 min-w-0 justify-center md:order-none md:justify-start ${hasViews ? 'flex' : 'hidden md:flex'}`}>
        {hasViews && <ViewSwitch views={views!} view={view!} onChange={onViewChange!} label={viewsLabel} />}
      </div>

      {/* 가운데: [◀] 제목 [▶] + 아래 작은 "이번 주" */}
      <div data-testid="calendar-center" className="order-1 flex min-w-0 flex-col items-center gap-1.5 md:order-none">
        <div data-testid="calendar-nav" className="flex items-center gap-1.5 sm:gap-2">
          <button type="button" aria-label={prevLabel} disabled={prevDisabled} className={`${buttonStyles.secondary} shrink-0 px-2 sm:px-2.5`} onClick={onPrev}>
            <ChevronLeft className="h-4 w-4" />
          </button>
          <h2 data-testid="calendar-title" className="whitespace-nowrap text-center text-base font-semibold tabular-nums sm:text-lg md:text-xl lg:text-2xl">{title}</h2>
          <button type="button" aria-label={nextLabel} disabled={nextDisabled} className={`${buttonStyles.secondary} shrink-0 px-2 sm:px-2.5`} onClick={onNext}>
            <ChevronRight className="h-4 w-4" />
          </button>
        </div>
        {showToday && (
          <button type="button" data-testid="calendar-today" onClick={onToday}
            className="whitespace-nowrap rounded-xl border border-border px-3 py-1 text-xs font-medium hover:bg-foreground/5">
            {todayLabel}
          </button>
        )}
      </div>

      {/* 오른쪽: 보조 정보·버튼. 모바일에서는 셋째 줄 가운데 */}
      <div data-testid="calendar-actions" className="order-2 flex min-w-0 flex-wrap items-center justify-center gap-2 md:order-none md:justify-end">
        {extra}
        {actions}
      </div>
    </div>
  );
}
