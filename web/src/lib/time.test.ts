import { describe, expect, it } from 'vitest';
import { remainingLabel } from '@/lib/time';

const NOW = new Date('2026-12-01T12:00:00').getTime();
const at = (hoursFromNow: number) => new Date(NOW + hoursFromNow * 60 * 60 * 1000).toISOString();

describe('remainingLabel', () => {
  it.each([
    [7 * 24, '7일 남음'],
    [7 * 24 - 0.01, '7일 남음'], // 방금 발급한 7일 코드
    [47, '2일 남음'],
    [30, '1일 남음'],
    [24, '1일 남음'],
    [23, '23시간 남음'],
    [0.2, '1시간 남음'],
  ])('%s시간 뒤 만료 → %s', (hours, expected) => {
    expect(remainingLabel(at(hours), NOW)).toBe(expected);
  });

  it('이미 지났으면 null', () => {
    expect(remainingLabel(at(0), NOW)).toBeNull();
    expect(remainingLabel(at(-1), NOW)).toBeNull();
  });
});
