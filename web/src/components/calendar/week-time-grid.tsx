import { useLayoutEffect, useRef, type ReactNode } from 'react';
import { Lock } from 'lucide-react';
import { hourRange, layoutLanes, type Lane, type TimeBlock } from '@/lib/calendarLayout';

/** 시간 축의 열 하나. 근무표는 날짜, 학원 시간표는 요일처럼 부르는 쪽이 정한다 */
export interface TimeGridColumn {
  key: string;
  /** 예: "화" 또는 "12/22 (화)" */
  label: ReactNode;
  sublabel?: ReactNode;
  /** 오늘(이번 요일) 강조 */
  highlight?: boolean;
  /** 마감 등으로 잠긴 열: 흐린 배경 + 자물쇠 (빈 칸 버튼은 부르는 쪽이 넣지 않는다) */
  locked?: boolean;
}

/** 한 시간 칸 높이(px) */
export const HOUR_HEIGHT = 48;

/** 시간 칸 본문 최대 높이: 넘으면 본문만 세로로 스크롤 (열 머리는 그대로) */
const BODY_MAX_HEIGHT = 'max-h-[30rem]';

const hourText = (h: number) => `${String(h).padStart(2, '0')}:00`;

/**
 * 주간 시간 축 달력 (표시 전용): 왼쪽 시간 열, 위쪽 열 머리, 블록은 시작~끝 높이로 놓고 겹치면 나란히.
 * 시간 범위는 일정이 있는 시간대 앞뒤 1시간(hourRange). 다음 날로 넘어가는 일정은 부르는 쪽에서 그날 24시(1440분)로 잘라
 * 넘기고, 블록 글자로 "익일 02:00"을 보여 준다 (다음 날 열에는 그리지 않는다).
 * 블록·빈 칸의 내용(버튼, 누르면 열 창)은 renderBlock·renderSlot으로 부르는 쪽이 정한다.
 * 본문이 길면 본문만 스크롤하고, 처음 그릴 때 scrollToMinute 시각을 맨 위로 둔다 (initialScrollMinute)
 */
export function WeekTimeGrid<T extends TimeBlock>({
  columns, items, renderBlock, renderSlot, label, fallbackRange, hourHeight = HOUR_HEIGHT, scrollToMinute,
}: {
  columns: TimeGridColumn[];
  items: T[];
  /** 블록 안 내용. 칸을 꽉 채우는 button을 권장 (Tab·Enter). lane: 겹침 칸 수(좁으면 글자를 줄이는 데 쓴다) */
  renderBlock: (item: T, lane: Lane) => ReactNode;
  /** 빈 시간 칸 내용 (예: 그 날짜로 "근무 추가" 버튼). 없으면 빈 칸 */
  renderSlot?: (columnKey: string, hour: number) => ReactNode;
  /** 격자 이름 (화면 읽기 프로그램) */
  label: string;
  /** 일정이 없을 때 보여 줄 시간 범위 */
  fallbackRange?: [number, number];
  hourHeight?: number;
  /** 처음 그릴 때 맨 위에 둘 시각(분). 없으면 범위 처음 */
  scrollToMinute?: number;
}) {
  const { startHour, endHour } = hourRange(items, fallbackRange);
  const bodyRef = useRef<HTMLDivElement>(null);
  const scrolled = useRef(false);
  // 처음 한 번만 (데이터를 다시 불러와도 보던 위치를 바꾸지 않는다)
  useLayoutEffect(() => {
    if (scrolled.current || scrollToMinute === undefined || !bodyRef.current) return;
    scrolled.current = true;
    bodyRef.current.scrollTop = ((scrollToMinute - startHour * 60) / 60) * hourHeight;
  }, [scrollToMinute, startHour, hourHeight]);
  const hours = Array.from({ length: endHour - startHour }, (_, i) => startHour + i);
  const lanes = layoutLanes(items);
  const template = { gridTemplateColumns: `3.5rem repeat(${columns.length}, minmax(0, 1fr))` };
  const topOf = (min: number) => ((min - startHour * 60) / 60) * hourHeight;

  return (
    <div role="group" aria-label={label} data-testid="week-time-grid" data-start-hour={startHour} data-end-hour={endHour}
      className="overflow-hidden rounded-2xl border border-border">
      {/* 본문 스크롤바 자리만큼 머리도 비워 두어 열이 어긋나지 않게 한다 */}
      <div className="grid overflow-y-hidden border-b border-border text-sm [scrollbar-gutter:stable]" style={template}>
        <div aria-hidden />
        {columns.map((c) => (
          <div key={c.key} data-testid="time-grid-head" data-column={c.key}
            className={`flex items-center justify-center gap-1 border-l border-border px-1 py-2 text-center font-medium ${
              c.highlight ? 'text-violet-600' : 'text-muted-foreground'
            } ${c.locked ? 'bg-foreground/[0.03]' : ''}`}>
            <span className="flex flex-col leading-tight">
              <span className="whitespace-nowrap">{c.label}</span>
              {c.sublabel && <span className="text-xs font-normal">{c.sublabel}</span>}
            </span>
            {c.locked && <Lock data-testid="day-locked" aria-label="근태 마감됨" className="h-3.5 w-3.5 shrink-0" />}
          </div>
        ))}
      </div>
      <div ref={bodyRef} data-testid="time-grid-body" data-scroll-to={scrollToMinute} className={`grid overflow-y-auto [scrollbar-gutter:stable] ${BODY_MAX_HEIGHT}`} style={template}>
        <div aria-hidden className="text-right text-xs text-muted-foreground">
          {hours.map((h) => (
            <div key={h} data-testid="time-grid-hour" style={{ height: hourHeight }} className="-mt-px border-t border-transparent pr-2 pt-0.5 tabular-nums">
              {hourText(h)}
            </div>
          ))}
        </div>
        {columns.map((c) => {
          const blocks = items.filter((i) => i.columnKey === c.key);
          return (
            <div key={c.key} data-column={c.key} className={`relative border-l border-border ${c.locked ? 'bg-foreground/[0.03]' : ''}`}
              style={{ height: hours.length * hourHeight }}>
              {hours.map((h) => (
                <div key={h} className="border-t border-border/60 first:border-t-0" style={{ height: hourHeight }}>
                  {renderSlot?.(c.key, h)}
                </div>
              ))}
              {blocks.map((b) => {
                const layout = lanes.get(b.id) ?? { lane: 0, lanes: 1 };
                const { lane, lanes: count } = layout;
                const top = topOf(Math.max(b.startMin, startHour * 60));
                const height = Math.max(topOf(Math.min(b.endMin, endHour * 60)) - top, hourHeight / 2);
                return (
                  <div key={b.id} data-testid="time-block" data-column={c.key} data-lane={lane} data-lanes={count}
                    className="absolute z-10 px-0.5 py-px"
                    style={{ top, height, left: `${(lane / count) * 100}%`, width: `${100 / count}%` }}>
                    {renderBlock(b, layout)}
                  </div>
                );
              })}
            </div>
          );
        })}
      </div>
    </div>
  );
}
