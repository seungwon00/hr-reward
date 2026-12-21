// @vitest-environment jsdom
import { act, useState } from 'react';
import { afterEach, describe, expect, it } from 'vitest';
import { CouponIcon } from '@/components/coupon/coupon-icon';
import { IconPicker } from '@/components/coupon/icon-picker';
import { cleanup, click, render } from '@/test/dom';
import { markup } from '@/test/markup';

afterEach(() => {
  cleanup();
  picked.changed = false;
  picked.value = null;
});

/** 마지막으로 고른 값 (onChange가 불리지 않았으면 changed: false) */
const picked: { changed: boolean; value: string | null } = { changed: false, value: null };
function Harness({ initial, kind }: { initial: string | null; kind?: 'coupon' | 'rule' }) {
  const [value, setValue] = useState<string | null>(initial);
  const onChange = (next: string | null) => {
    picked.changed = true;
    picked.value = next;
    setValue(next);
  };
  return <IconPicker label="아이콘" value={value} kind={kind} onChange={onChange} />;
}

const radios = () => [...document.querySelectorAll<HTMLButtonElement>('[role="radio"]')];
const checked = () => radios().filter((r) => r.getAttribute('aria-checked') === 'true');
const press = async (el: Element, key: string) => {
  await act(async () => { el.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true })); });
};

describe('아이콘 고르기 격자', () => {
  it('라디오 그룹: 기본 아이콘 + 26칸, 칸마다 화면 이름(aria-label), 그룹 이름 연결', async () => {
    await render(<Harness initial="COFFEE" />);
    const group = document.querySelector('[role="radiogroup"]')!;
    const labelId = group.getAttribute('aria-labelledby')!;
    expect(document.getElementById(labelId)?.textContent).toContain('아이콘');
    expect(radios()).toHaveLength(27);
    expect(radios()[0].getAttribute('aria-label')).toBe('기본 아이콘 (쿠폰)');
    expect(radios().map((r) => r.getAttribute('aria-label'))).toContain('커피');
    expect(radios().every((r) => r.getAttribute('aria-label'))).toBe(true);
    // 그림은 장식: 칸 안 아이콘은 aria-hidden
    expect(radios().every((r) => r.querySelector('[aria-hidden="true"] svg'))).toBe(true);
  });

  it('고른 칸 하나만 aria-checked, Tab으로는 그 칸에만 들어온다(tabindex 0)', async () => {
    await render(<Harness initial="COFFEE" />);
    expect(checked().map((r) => r.getAttribute('aria-label'))).toEqual(['커피']);
    expect(radios().filter((r) => r.tabIndex === 0)).toEqual(checked());
  });

  it('방향키·Home·End로 옮기면 고르고 포커스도 옮긴다 (끝에서 처음으로 돈다)', async () => {
    await render(<Harness initial={null} />);
    expect(checked()[0].getAttribute('aria-label')).toBe('기본 아이콘 (쿠폰)');

    await press(radios()[0], 'ArrowRight');
    expect(picked.value).toBe('SNACK');
    expect(document.activeElement?.getAttribute('aria-label')).toBe('간식');
    await press(radios()[1], 'ArrowDown');
    expect(picked.value).toBe('CANDY');
    await press(radios()[2], 'ArrowLeft');
    expect(picked.value).toBe('SNACK');
    await press(radios()[1], 'End');
    expect(picked.value).toBe('HEART');
    await press(radios()[26], 'ArrowRight');
    expect(picked.value).toBeNull();
    await press(radios()[0], 'ArrowUp');
    expect(picked.value).toBe('HEART');
    await press(radios()[26], 'Home');
    expect(picked.value).toBeNull();
    expect(radios().filter((r) => r.tabIndex === 0)).toEqual([radios()[0]]);
  });

  it('누르면 고르고, "기본 아이콘"을 누르면 지운다(null)', async () => {
    await render(<Harness initial="COFFEE" />);
    await click(radios().find((r) => r.getAttribute('aria-label') === '피자 파티')!);
    expect(picked.value).toBe('PIZZA');
    await click(radios()[0]);
    expect(picked.value).toBeNull();
  });

  it('모르는 키는 기본 아이콘 칸이 고른 상태로 보이고, 건드리지 않으면 값은 그대로다', async () => {
    await render(<Harness initial="UNKNOWN_KEY" kind="rule" />);
    expect(checked().map((r) => r.getAttribute('aria-label'))).toEqual(['기본 아이콘 (별)']);
    expect(picked.changed).toBe(false);
  });
});

describe('아이콘 표시', () => {
  it('장식용(aria-hidden), 모르는 키·null은 기본 아이콘 (쿠폰 Ticket, 규칙 Star)', () => {
    expect(markup(<CouponIcon iconKey="SNACK" />)).toMatch(/^<span aria-hidden="true" data-coupon-icon="SNACK"[^>]*><svg[^>]*lucide-cookie/);
    expect(markup(<CouponIcon iconKey="UNKNOWN_KEY" />)).toMatch(/data-coupon-icon="default-coupon"[^>]*><svg[^>]*lucide-ticket/);
    expect(markup(<CouponIcon iconKey={null} kind="rule" />)).toMatch(/data-coupon-icon="default-rule"[^>]*><svg[^>]*lucide-star/);
  });
});
