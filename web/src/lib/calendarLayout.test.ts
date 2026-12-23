import { describe, expect, it } from 'vitest';
import { hourRange, layoutLanes, minutesOf, type TimeBlock } from '@/lib/calendarLayout';

const block = (id: number, start: string, end: string, columnKey = 'mon'): TimeBlock =>
  ({ id, columnKey, startMin: minutesOf(start), endMin: end === '24:00' ? 1440 : minutesOf(end) });

describe('시간 축 배치', () => {
  it('시각 → 분 ("HH:mm", 로컬 날짜시각 문자열)', () => {
    expect(minutesOf('09:30')).toBe(570);
    expect(minutesOf('14:05:00')).toBe(845);
    expect(minutesOf('2030-01-07T23:48:00')).toBe(1428);
  });

  it('시간 범위: 일정 앞뒤 1시간, 일정이 없으면 기본 9~18시, 0~24시 안으로', () => {
    expect(hourRange([block(1, '14:00', '20:30')])).toEqual({ startHour: 13, endHour: 22 });
    expect(hourRange([])).toEqual({ startHour: 9, endHour: 18 });
    expect(hourRange([block(1, '00:30', '24:00')])).toEqual({ startHour: 0, endHour: 24 });
  });

  it('겹치는 일정은 나란히 (칸 번호·칸 수)', () => {
    const lanes = layoutLanes([block(1, '09:00', '13:00'), block(2, '10:00', '12:00'), block(3, '15:00', '18:00')]);
    expect(lanes.get(1)).toEqual({ lane: 0, lanes: 2 });
    expect(lanes.get(2)).toEqual({ lane: 1, lanes: 2 });
    // 겹치지 않는 일정은 혼자 한 칸
    expect(lanes.get(3)).toEqual({ lane: 0, lanes: 1 });
  });

  it('맞닿는 것(13시 끝·13시 시작)은 겹침이 아니고, 빈 칸은 다시 쓴다', () => {
    const touching = layoutLanes([block(1, '09:00', '13:00'), block(2, '13:00', '18:00')]);
    expect(touching.get(2)).toEqual({ lane: 0, lanes: 1 });
    const chain = layoutLanes([block(1, '09:00', '12:00'), block(2, '10:00', '14:00'), block(3, '12:00', '13:00')]);
    expect(chain.get(3)).toEqual({ lane: 0, lanes: 2 });
  });

  it('겹침은 열마다 따로: 다른 열에 같은 시간 일정이 있어도 각 열의 단독 블록은 열 폭 전체', () => {
    // 12/22 최직원 09~20 혼자, 12/23 박직원 18~22 혼자, 12/24 00:13~ 혼자 (주 전체로 계산하면 1/7로 찌그러졌던 경우)
    const lanes = layoutLanes([
      block(1, '09:00', '20:00', '2026-12-22'), block(2, '18:00', '22:00', '2026-12-23'), block(3, '00:13', '08:00', '2026-12-24'),
      block(4, '10:00', '19:00', '2026-12-21'), block(5, '12:00', '15:00', '2026-12-21'),
    ]);
    expect(lanes.get(1)).toEqual({ lane: 0, lanes: 1 });
    expect(lanes.get(2)).toEqual({ lane: 0, lanes: 1 });
    expect(lanes.get(3)).toEqual({ lane: 0, lanes: 1 });
    // 같은 열(12/21)에서 겹치는 두 개만 나란히
    expect(lanes.get(4)).toEqual({ lane: 0, lanes: 2 });
    expect(lanes.get(5)).toEqual({ lane: 1, lanes: 2 });
  });

  it('같은 열 A(9~12)·B(11~14)·C(15~17): A·B는 둘로 나누고 C는 한 칸', () => {
    const lanes = layoutLanes([block(1, '09:00', '12:00'), block(2, '11:00', '14:00'), block(3, '15:00', '17:00')]);
    expect(lanes.get(1)).toEqual({ lane: 0, lanes: 2 });
    expect(lanes.get(2)).toEqual({ lane: 1, lanes: 2 });
    expect(lanes.get(3)).toEqual({ lane: 0, lanes: 1 });
  });
});
