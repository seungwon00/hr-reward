import { describe, expect, it } from 'vitest';
import { ShiftDescription, TakeConfirmBody } from '@/components/schedule/swap-panels';
import { markup, textOf } from '@/test/markup';

// 다이얼로그 틀(Radix AlertDialog)은 포털이라 정적 렌더로는 안 그려진다. 다이얼로그 안에 들어가는 본문을 확인한다
describe('받기 확인 다이얼로그 본문', () => {
  it('근무 날짜·시간을 크게 보여 주고, 경고가 없으면 경고 박스도 없다', () => {
    const html = markup(<TakeConfirmBody content={{ shift: '12/18(금) 18:00–22:00', originalMemberName: '정직원', warnings: [] }} />);

    expect(html).toMatch(/data-testid="take-shift" class="[^"]*text-2xl[^"]*">12\/18\(금\) 18:00–22:00</);
    expect(textOf(html)).toContain('정직원님 근무를 가져와요.');
    expect(html).not.toContain('take-warning');
  });

  it('주휴·52시간 경고는 주황 경고 박스로 하나씩', () => {
    const html = markup(<TakeConfirmBody content={{
      shift: '12/18(금) 18:00–22:00', originalMemberName: '정직원',
      warnings: ['이번 주 15시간을 넘어 주휴수당 대상이 돼요', '이번 주 52시간을 넘어요'],
    }} />);
    const boxes = [...html.matchAll(/<p[^>]*data-testid="take-warning"[^>]*class="([^"]*)"[^>]*>(.*?)<\/p>/g)];

    expect(boxes.map((m) => textOf(m[2]))).toEqual(['이번 주 15시간을 넘어 주휴수당 대상이 돼요', '이번 주 52시간을 넘어요']);
    for (const [, className] of boxes) expect(className).toContain('bg-amber-500/10');
  });

  it('올리기·취소·되돌리기 다이얼로그 설명: 어느 근무인지 + 안내', () => {
    expect(textOf(markup(<ShiftDescription shift="12/18(금) 18:00–22:00" note="취소하면 동료 목록에서 사라져요." />)))
      .toBe('12/18(금) 18:00–22:00취소하면 동료 목록에서 사라져요.');
  });
});
