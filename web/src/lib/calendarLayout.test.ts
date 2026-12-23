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
});
