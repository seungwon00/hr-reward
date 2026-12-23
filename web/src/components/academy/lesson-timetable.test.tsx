// @vitest-environment jsdom
import { act } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AcademyClass, ClassSchedule } from '@/api/academy';
import { LessonTimetable } from '@/components/academy/lesson-timetable';
import { cleanup, click, render, textOf } from '@/test/dom';

// 학원 수업 주간 시간표: 요일·시간 배치, 겹침 나란히, 모바일 카드, 강사 필터, 빈 화면, 앞으로만 이동

function mockWidth(wide: boolean) {
  vi.stubGlobal('matchMedia', (query: string) => ({
    matches: query.includes('min-width: 48rem') ? wide : false, media: query, addEventListener: () => {}, removeEventListener: () => {},
  }));
}
beforeEach(() => mockWidth(true));
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const TODAY = '2030-01-09'; // 수요일, 이 주는 01-07(월) ~ 01-13(일)
const slot = (scheduleId: number, dayOfWeek: number, start: string, end: string): ClassSchedule =>
  ({ scheduleId, dayOfWeek, startTime: `${start}:00`, endTime: `${end}:00`, validFrom: '2029-01-01', validTo: null });
const lesson = (classId: number, name: string, teacher: [number, string] | null, schedules: ClassSchedule[]): AcademyClass =>
  ({ classId, name, active: true, teacherMemberId: teacher?.[0] ?? null, teacherName: teacher?.[1] ?? null, schedules, students: [] });
const CLASSES = [
  lesson(1, '초등 수학', [7, '김강사'], [slot(11, 1, '15:00', '16:30'), slot(12, 3, '15:00', '16:30')]),
  lesson(2, '영어 A', [8, '이강사'], [slot(21, 1, '16:00', '17:00')]),
  lesson(3, '자습', null, [slot(31, 5, '18:00', '20:00')]),
];

const blocks = () => [...document.querySelectorAll<HTMLElement>('[data-testid="time-block"]')];
const draw = (props: Partial<Parameters<typeof LessonTimetable>[0]> = {}) => {
  const onOpen = vi.fn();
  return render(<LessonTimetable classes={CLASSES} today={TODAY} onOpen={onOpen} nowMin={15 * 60}
    empty={<p data-testid="empty">빈 화면</p>} {...props} />).then(() => onOpen);
};

describe('수업 시간표 (데스크톱)', () => {
  it('요일(날짜) 열·시간에 블록: 수업 이름·시간·강사, 시간 범위는 수업 앞뒤 1시간', async () => {
    await draw();
    expect(document.querySelector('[data-testid="week-time-grid"]')!.getAttribute('data-start-hour')).toBe('14');
    expect(document.querySelector('[data-testid="week-time-grid"]')!.getAttribute('data-end-hour')).toBe('21');
    const mondayMath = blocks().find((b) => b.dataset.column === '2030-01-07' && textOf(b).includes('초등 수학'))!;
    expect(textOf(mondayMath)).toContain('15:00 ~ 16:30');
    expect(textOf(mondayMath)).toContain('김강사');
    expect(blocks().find((b) => textOf(b).includes('자습'))!.dataset.column).toBe('2030-01-11');
    expect(textOf(blocks().find((b) => textOf(b).includes('자습'))!)).toContain('담당 없음');
  });

  it('같은 날 겹치는 수업은 나란히, 혼자인 수업은 열 폭 전체', async () => {
    await draw();
    const monday = blocks().filter((b) => b.dataset.column === '2030-01-07');
    expect(monday.map((b) => b.style.width)).toEqual(['50%', '50%']);
    expect(blocks().find((b) => b.dataset.column === '2030-01-09')!.style.width).toBe('100%');
  });

  it('블록 글자는 위쪽에 붙고(sticky) 블록은 overflow-clip이라 스크롤해도 수업 이름이 보인다', async () => {
    await draw();
    const button = document.querySelector<HTMLButtonElement>('[data-testid="lesson-block"]')!;
    expect(button.className).toContain('overflow-clip');
    expect(button.querySelector('[data-testid="block-text"]')!.className).toContain('sticky top-0');
  });

  it('블록을 누르면 그 수업을 연다', async () => {
    const onOpen = await draw();
    await click(blocks().find((b) => textOf(b).includes('영어 A'))!.querySelector('button')!);
    expect(onOpen).toHaveBeenCalledWith(CLASSES[1]);
  });

  it('머리: 가운데 기간, 이번 주는 ◀ 막힘(지난 시간표 데이터 없음), 다음 주로 가면 ◀·이번 주가 열린다', async () => {
    await draw();
    const prev = document.querySelector<HTMLButtonElement>('[aria-label="이전 주"]')!;
    expect(prev.disabled).toBe(true);
    expect(document.querySelector('[data-testid="calendar-today"]')).toBeNull();
    await click(document.querySelector('[aria-label="다음 주"]')!);
    expect(textOf(document.querySelector('[data-testid="lesson-week"] .hidden')!)).toBe('1/14 (월) ~ 1/20 (일)');
    expect(prev.disabled).toBe(false);
    await click(document.querySelector('[data-testid="calendar-today"]')!);
    expect(textOf(document.querySelector('[data-testid="lesson-week"] .hidden')!)).toBe('1/7 (월) ~ 1/13 (일)');
  });
});

describe('강사 필터', () => {
  it('원장·실장: 강사를 고르면 그 강사 수업만, "담당 없음"도 고를 수 있다', async () => {
    await draw({ teacherFilter: true });
    const select = document.querySelector<HTMLSelectElement>('#lesson-teacher-filter')!;
    expect([...select.options].map((o) => o.textContent)).toEqual(['전체', '김강사', '이강사', '담당 없음']);
    await act(async () => {
      select.value = '8';
      select.dispatchEvent(new Event('change', { bubbles: true }));
    });
    expect(blocks().map((b) => textOf(b.querySelector('[data-testid="block-name"]')!))).toEqual(['영어 A']);
  });

  it('강사 본인 화면(필터 없음): 고르는 칸이 없다', async () => {
    await draw();
    expect(document.querySelector('#lesson-teacher-filter')).toBeNull();
  });
});

describe('모바일·빈 화면', () => {
  it('md 미만: 요일별 카드(요일 → 시간순), 오늘 요일 강조', async () => {
    mockWidth(false);
    const onOpen = await draw();
    expect(document.querySelector('[data-testid="week-time-grid"]')).toBeNull();
    const cards = [...document.querySelectorAll<HTMLElement>('[data-testid="lesson-day-card"]')];
    expect(cards).toHaveLength(7);
    const monday = cards[0];
    expect([...monday.querySelectorAll('button')].map((b) => textOf(b))).toEqual(['초등 수학15:00 ~ 16:30김강사', '영어 A16:00 ~ 17:00이강사']);
    const today = cards.find((c) => c.dataset.date === TODAY)!;
    expect(textOf(today)).toContain('오늘');
    expect(today.className).toContain('border-violet-300');
    await click(monday.querySelector('button')!);
    expect(onOpen).toHaveBeenCalledWith(CLASSES[0]);
  });

  it('운영 중인 수업이 없으면 부르는 쪽이 준 빈 화면', async () => {
    await draw({ classes: [] });
    expect(document.querySelector('[data-testid="empty"]')).not.toBeNull();
    expect(document.querySelector('[data-testid="week-time-grid"]')).toBeNull();
  });
});
