import type { ReactNode } from 'react';
import { monthGrid, monthOf } from '@/lib/calendar';

const WEEKDAYS = ['월', '화', '수', '목', '금', '토', '일'];

/** 칸에 보이는 칩 최대 개수. 넘으면 "+N개" */
export const MONTH_MAX_CHIPS = 3;

/**
 * 월 달력 격자 (표시 전용): 월요일 시작 7칸, 앞뒤 달 날짜는 흐린 배경, 오늘은 진한 원, 칸마다 칩 최대 3개 + "+N개".
 * 칸은 button이라 Tab으로 옮기고 Enter로 고른다. 내용(칩·색·이름)은 부르는 쪽이 정하고, 정보는 글자로 칸에 직접 보인다.
 * 모바일(sm 미만)에서는 칩 대신 점(dot) 하나만 보이고 내용은 부르는 쪽의 상세에서 보여 준다
 */
export function MonthGrid({
  month, today, label, selected, onSelect, cellLabel, tone, chips, dot, marker, cellClassName, dayClassName = 'h-6 w-6 text-xs sm:h-7 sm:w-7 sm:text-sm',
  maxChips = MONTH_MAX_CHIPS, dimmed = false,
}: {
  /** "2026-12" */
  month: string;
  today: string;
  /** 격자 이름 (화면 읽기 프로그램) */
  label: string;
  selected?: string;
  onSelect?: (date: string) => void;
  /** 칸 이름: 날짜·상태를 글자로 (색만으로 전하지 않는다) */
  cellLabel: (date: string) => string;
  /** 칸 안쪽 상태 색 (예: 정상 초록). 없으면 기본 */
  tone?: (date: string) => string | undefined;
  /** 데스크톱 칩들. maxChips개까지 보이고 나머지는 "+N개" */
  chips?: (date: string) => ReactNode[];
  /** 모바일 점 색. null이면 점 없음 */
  dot?: (date: string) => string | null;
  /** 날짜 숫자 옆 표시 (예: 마감 자물쇠) */
  marker?: (date: string) => ReactNode;
  /** 칸 높이 등 (예: 근무 있는 칸만 높게) */
  cellClassName?: (date: string) => string;
  /** 날짜 숫자(원) 크기 */
  dayClassName?: string;
  maxChips?: number;
  /** 불러오는 중이면 흐리게 */
  dimmed?: boolean;
}) {
  return (
    <div aria-label={label} data-testid="month-grid"
      className={`overflow-hidden rounded-2xl border border-border ${dimmed ? 'opacity-50' : ''}`}>
      <div aria-hidden className="grid grid-cols-7 border-b border-border text-center text-xs font-medium text-muted-foreground">
        {WEEKDAYS.map((w, i) => (
          <div key={w} data-testid="month-weekday" className={`py-2 ${i === 6 ? 'text-destructive/70' : ''}`}>{w}</div>
        ))}
      </div>
      <div className="grid grid-cols-7 gap-px bg-border">
        {monthGrid(month).map((date) => {
          const inMonth = monthOf(date) === month;
          const isToday = date === today;
          const isSelected = date === selected;
          const all = chips?.(date) ?? [];
          const shown = all.slice(0, maxChips);
          const more = all.length - shown.length;
          const dotClass = dot?.(date) ?? null;
          return (
            <button key={date} type="button" data-date={date} data-in-month={inMonth}
              aria-pressed={onSelect ? isSelected : undefined} aria-label={cellLabel(date)}
              onClick={onSelect ? () => onSelect(date) : undefined}
              className={`flex min-h-11 flex-col p-0.5 text-left transition-colors motion-reduce:transition-none sm:p-1 ${
                inMonth ? 'bg-card' : 'bg-muted text-muted-foreground'
              } ${isSelected ? 'ring-2 ring-inset ring-violet-500' : ''} ${cellClassName?.(date) ?? ''}`}>
              <span className={`flex flex-1 flex-col gap-1 rounded-lg p-0.5 sm:p-1 ${tone?.(date) ?? 'hover:bg-foreground/5'}`}>
                <span className="flex items-center justify-center gap-0.5 sm:justify-start">
                  <span data-testid={isToday ? 'month-today' : undefined}
                    className={`flex ${dayClassName} items-center justify-center rounded-full tabular-nums ${
                      isToday ? 'bg-foreground font-semibold text-background' : ''
                    }`}>
                    {Number(date.slice(8))}
                  </span>
                  {marker?.(date)}
                </span>
                {dotClass && (
                  <span className="flex justify-center gap-0.5 sm:hidden">
                    <span className={`h-1.5 w-1.5 rounded-full ${dotClass}`} />
                  </span>
                )}
                {all.length > 0 && (
                  <span className="hidden flex-col gap-0.5 sm:flex">
                    {shown}
                    {more > 0 && <span data-testid="month-more" className="text-xs text-muted-foreground">+{more}개</span>}
                  </span>
                )}
              </span>
            </button>
          );
        })}
      </div>
    </div>
  );
}
