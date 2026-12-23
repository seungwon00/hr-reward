import { useState, type ReactNode } from 'react';
import type { AcademyClass } from '@/api/academy';
import { CalendarHeader, type CalendarView } from '@/components/calendar/calendar-header';
import { WeekTimeGrid, type TimeGridColumn } from '@/components/calendar/week-time-grid';
import { INPUT } from '@/components/coupon/coupon-shared';
import { hhmm, lessonBlocks, teacherOptions, type LessonBlock, type TeacherFilter } from '@/lib/academy';
import { seoulNow } from '@/lib/attendance';
import { hourRange, initialScrollMinute, minutesOf } from '@/lib/calendarLayout';
import { ACADEMY_WORDS } from '@/lib/orgTerms';
import { addDays, dayLabel, monthDayLabel, weekDates, weekStartOf } from '@/lib/schedule';
import { MD_QUERY, useMediaQuery } from '@/lib/useMediaQuery';
import { useOrgTerms } from '@/lib/useOrgTerms';

/**
 * 수업별 블록 색. 같은 수업은 늘 같은 색이고, 색만으로 구분하지 않도록 블록 첫 줄에 수업 이름을 항상 쓴다
 */
const LESSON_TONE_CLASSES = [
  'bg-violet-500/15 text-violet-800 hover:bg-violet-500/25 dark:text-violet-200',
  'bg-sky-500/15 text-sky-800 hover:bg-sky-500/25 dark:text-sky-200',
  'bg-emerald-500/15 text-emerald-800 hover:bg-emerald-500/25 dark:text-emerald-200',
  'bg-rose-500/15 text-rose-800 hover:bg-rose-500/25 dark:text-rose-200',
  'bg-amber-500/15 text-amber-800 hover:bg-amber-500/25 dark:text-amber-200',
  'bg-teal-500/15 text-teal-800 hover:bg-teal-500/25 dark:text-teal-200',
];

/** 겹침이 이만큼 이상이면 블록이 좁아 수업 이름만 보이고 시간·강사는 title·aria-label로 */
const COMPACT_LANES = 3;

const rangeLabel = (from: string, to: string) => `${dayLabel(from)} ~ ${dayLabel(to)}`;
const shortRangeLabel = (from: string, to: string) => `${monthDayLabel(from)} ~ ${monthDayLabel(to)}`;
const timeText = (b: LessonBlock) => `${hhmm(b.schedule.startTime)} ~ ${hhmm(b.schedule.endTime)}`;
const blockLabel = (b: LessonBlock) =>
  `${b.academyClass.name} ${dayLabel(b.date)} ${timeText(b)}${b.academyClass.teacherName ? ` 담당 ${b.academyClass.teacherName}` : ' 담당 없음'}`;

/**
 * 수업 주간 시간표 (학원). 머리는 CalendarHeader(가운데 [◀] 기간 [▶] + 이번 주), 데스크톱은 요일(날짜) × 시간 WeekTimeGrid,
 * 모바일(md 미만)은 요일별 카드(오늘 강조). 시간표는 날짜마다 그날 유효한 것만 쓴다(유효 기간이 바뀌는 주도 맞게 보임).
 * 수업 데이터에는 오늘 이후에도 유효한 시간표만 있어서 이번 주보다 앞으로는 가지 않는다.
 * 블록·카드를 누르면 onOpen(수업): 부르는 쪽이 그 수업 상세(수정)를 연다
 */
export function LessonTimetable<K extends string>({
  classes, today, onOpen, teacherFilter = false, views, view, onViewChange, nowMin, empty,
}: {
  classes: AcademyClass[];
  today: string;
  onOpen: (academyClass: AcademyClass) => void;
  /** 원장·실장: 강사별로 거르기. 강사 본인 화면은 자기 수업만 받으므로 false */
  teacherFilter?: boolean;
  /** 머리 왼쪽 보기 전환 (예: 시간표 / 목록) */
  views?: readonly CalendarView<K>[];
  view?: K;
  onViewChange?: (key: K) => void;
  /** 지금 시각(분, 서울). 테스트에서 고정할 수 있게 받는다 */
  nowMin?: number;
  /** 운영 중인 수업이 하나도 없을 때 보일 빈 화면 (역할별 버튼은 부르는 쪽이 정한다) */
  empty: ReactNode;
}) {
  const terms = useOrgTerms();
  const thisWeek = weekStartOf(today);
  const [weekStart, setWeekStart] = useState(thisWeek);
  const [teacher, setTeacher] = useState<TeacherFilter>(null);
  const wide = useMediaQuery(MD_QUERY, true);
  const dates = weekDates(weekStart);
  const blocks = lessonBlocks(classes, dates, teacher);
  const options = teacherFilter ? teacherOptions(classes) : [];
  const hasLessons = classes.some((c) => c.active);

  const filter = options.length > 0 && (
    <label htmlFor="lesson-teacher-filter" className="flex items-center gap-2 text-sm text-muted-foreground">
      <span className="whitespace-nowrap">{terms.member}</span>
      <select id="lesson-teacher-filter" value={teacher === null ? '' : String(teacher)}
        onChange={(e) => setTeacher(e.target.value === '' ? null : e.target.value === 'none' ? 'none' : Number(e.target.value))}
        className={`${INPUT} py-1.5 text-foreground`}>
        <option value="">전체</option>
        {options.map((o) => <option key={String(o.value)} value={String(o.value)}>{o.label}</option>)}
      </select>
    </label>
  );

  const header = (
    <CalendarHeader testId="lesson-timetable-header"
      title={<span data-testid="lesson-week">
        <span className="hidden lg:inline">{rangeLabel(dates[0], dates[6])}</span>
        <span className="lg:hidden">{shortRangeLabel(dates[0], dates[6])}</span>
      </span>}
      prevLabel="이전 주" nextLabel="다음 주" todayLabel="이번 주"
      prevDisabled={weekStart <= thisWeek}
      onPrev={() => setWeekStart((ws) => (ws <= thisWeek ? ws : addDays(ws, -7)))}
      onNext={() => setWeekStart((ws) => addDays(ws, 7))}
      onToday={() => setWeekStart(thisWeek)} showToday={weekStart !== thisWeek}
      views={views} view={view} onViewChange={onViewChange} viewsLabel={`${ACADEMY_WORDS.lessonsMenu} 보기`}
      actions={filter || undefined} />
  );

  if (!hasLessons) {
    return (
      <div className="flex flex-col gap-4">
        {header}
        {empty}
      </div>
    );
  }

  return (
    <div className="flex flex-col gap-4" data-testid="lesson-timetable">
      {header}
      {blocks.length === 0 && (
        // 거른 결과·이번 주에 수업이 없을 때는 그림 없이 한 줄 (설계 3.6)
        <p className="text-sm text-muted-foreground">이 주에 열리는 {ACADEMY_WORDS.lesson}이 없어요.</p>
      )}
      {blocks.length > 0 && (wide
        ? <LessonGrid blocks={blocks} dates={dates} today={today} onOpen={onOpen} nowMin={nowMin} />
        : <LessonDayCards blocks={blocks} dates={dates} today={today} onOpen={onOpen} />)}
    </div>
  );
}

/** 데스크톱: 요일(날짜) 열 × 시간 축. 같은 시간 겹치는 수업은 나란히 */
function LessonGrid({ blocks, dates, today, onOpen, nowMin }: {
  blocks: LessonBlock[];
  dates: string[];
  today: string;
  onOpen: (academyClass: AcademyClass) => void;
  nowMin?: number;
}) {
  const columns: TimeGridColumn[] = dates.map((date) => ({ key: date, label: dayLabel(date), highlight: date === today }));
  const { startHour, endHour } = hourRange(blocks);
  const scrollToMinute = initialScrollMinute({
    thisWeek: dates.includes(today), nowMin: nowMin ?? minutesOf(seoulNow()), blocks, startHour, endHour,
  });
  return (
    <WeekTimeGrid label={`${rangeLabel(dates[0], dates[6])} ${ACADEMY_WORDS.lesson} 시간표`} columns={columns} items={blocks}
      scrollToMinute={scrollToMinute}
      renderBlock={(b, { lanes }) => {
        const compact = lanes >= COMPACT_LANES;
        return (
          <button type="button" data-testid="lesson-block" data-tone={b.tone} aria-label={`${blockLabel(b)} 열기`} title={blockLabel(b)}
            onClick={() => onOpen(b.academyClass)}
            className={`h-full w-full overflow-clip rounded-lg px-1 py-1 text-left text-xs leading-tight ${LESSON_TONE_CLASSES[b.tone]}`}>
            {/* 글자는 블록 위쪽에 붙여(sticky) 스크롤로 블록 시작이 가려져도 수업 이름이 보이게 */}
            <span data-testid="block-text" className="sticky top-0 flex flex-col">
              <span data-testid="block-name" className="min-w-[2em] overflow-hidden whitespace-nowrap font-semibold">{b.academyClass.name}</span>
              {!compact && <span className="truncate tabular-nums">{timeText(b)}</span>}
              {!compact && <span className="truncate">{b.academyClass.teacherName ?? '담당 없음'}</span>}
            </span>
          </button>
        );
      }} />
  );
}

/** 모바일: 요일별 카드(요일 → 시간순 수업). 오늘 요일은 강조 */
function LessonDayCards({ blocks, dates, today, onOpen }: {
  blocks: LessonBlock[];
  dates: string[];
  today: string;
  onOpen: (academyClass: AcademyClass) => void;
}) {
  return (
    <ul className="flex flex-col gap-3" data-testid="lesson-day-cards">
      {dates.map((date) => {
        const day = blocks.filter((b) => b.date === date);
        const isToday = date === today;
        return (
          <li key={date} data-testid="lesson-day-card" data-date={date}
            className={`flex flex-col gap-2 rounded-2xl border p-3 ${isToday ? 'border-violet-300 bg-violet-500/5 dark:border-violet-800' : 'border-border'}`}>
            <h4 className={`text-sm font-semibold ${isToday ? 'text-violet-600' : ''}`}>
              {dayLabel(date)}{isToday && <span className="ml-1 text-xs font-medium">· 오늘</span>}
            </h4>
            {day.length === 0 && <p className="text-xs text-muted-foreground">{ACADEMY_WORDS.lesson} 없음</p>}
            {day.length > 0 && (
              <ul className="flex flex-col gap-1.5">
                {day.map((b) => (
                  <li key={b.id}>
                    <button type="button" aria-label={`${blockLabel(b)} 열기`} onClick={() => onOpen(b.academyClass)}
                      className={`flex w-full flex-wrap items-center gap-x-2 gap-y-0.5 rounded-xl px-3 py-2 text-left text-sm ${LESSON_TONE_CLASSES[b.tone]}`}>
                      <span className="font-semibold">{b.academyClass.name}</span>
                      <span className="tabular-nums">{timeText(b)}</span>
                      <span className="text-xs">{b.academyClass.teacherName ?? '담당 없음'}</span>
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </li>
        );
      })}
    </ul>
  );
}
