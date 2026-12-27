// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { CouponTemplate } from '@/api/coupon';
import type { ExchangeItem, RewardRule, StudentPoints } from '@/api/studentPoints';
import { ExchangeItemsPanel } from '@/components/academy/exchange-items-panel';
import { RewardRulesPanel } from '@/components/academy/reward-rules-panel';
import { StudentPointsPanel } from '@/components/academy/student-points-panel';
import { button, cleanup, click, dialog, render, textOf, type, waitFor } from '@/test/dom';

// 학원 포인트·쿠폰 화면 정리: 포인트 규칙 자동 이름, 교환 상품 한 폼, 빈 화면 버튼(원장·실장만), 학생 상세 상품 버튼

const api = vi.hoisted(() => ({
  createCouponTemplate: vi.fn(), getRewardRules: vi.fn(), createRewardRule: vi.fn(), updateRewardRule: vi.fn(),
  getExchangeItems: vi.fn(), createExchangeItem: vi.fn(), getStudentBalances: vi.fn(), getStudentPoints: vi.fn(),
  exchangePoints: vi.fn(),
}));
vi.mock('@/api/coupon', async (original) => ({
  ...(await original<typeof import('@/api/coupon')>()), createCouponTemplate: api.createCouponTemplate,
}));
vi.mock('@/api/studentPoints', async (original) => ({
  ...(await original<typeof import('@/api/studentPoints')>()),
  getRewardRules: api.getRewardRules, createRewardRule: api.createRewardRule, updateRewardRule: api.updateRewardRule,
  getExchangeItems: api.getExchangeItems, createExchangeItem: api.createExchangeItem,
  getStudentBalances: api.getStudentBalances, getStudentPoints: api.getStudentPoints, exchangePoints: api.exchangePoints,
}));

const rule = (over: Partial<RewardRule> = {}): RewardRule => ({
  ruleId: 9, name: '간식', iconKey: null, metric: 'ATTENDANCE_DAYS', threshold: 3, period: 'MONTH', points: 10, active: true, ...over,
});
const item = (over: Partial<ExchangeItem> = {}): ExchangeItem => ({
  itemId: 5, templateId: 3, name: '간식 1개', description: null, iconKey: 'SNACK', validDays: 30, price: 20, active: true,
  available: true, ...over,
});
const template = (templateId: number): CouponTemplate => ({
  templateId, name: '간식 1개', description: null, iconKey: null, validDays: 30, active: true, createdAt: '2030-01-01T00:00:00',
});
const apiError = () => Object.assign(new Error('실패'), { status: 500 });

beforeEach(() => {
  api.getRewardRules.mockResolvedValue([]);
  api.createRewardRule.mockResolvedValue(rule());
  api.updateRewardRule.mockResolvedValue(rule());
  api.getExchangeItems.mockResolvedValue([]);
  api.createCouponTemplate.mockResolvedValue(template(3));
  api.createExchangeItem.mockResolvedValue(item());
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

const input = (id: string) => document.querySelector<HTMLInputElement>(`#${id}`)!;
const emptyState = () => document.querySelector<HTMLElement>('[data-testid="empty-state"]');

describe('포인트 규칙: 이름 대신 내용', () => {
  it('이름을 비우면 내용 문구("출석 3번마다 +10점")를 이름으로 보낸다', async () => {
    await render(<RewardRulesPanel storeId={1} />);
    await type(input('rule-threshold'), '3');
    await type(input('rule-points'), '10');
    expect(input('rule-name').placeholder).toBe('출석 3번마다 +10점');
    await click(button('규칙 추가')!);
    await waitFor(() => api.createRewardRule.mock.calls.length === 1);
    expect(api.createRewardRule.mock.calls[0][1]).toMatchObject({ name: '출석 3번마다 +10점', threshold: 3, points: 10 });
  });

  it('목록은 내용이 먼저, 이름은 내용과 다를 때만 작게', async () => {
    api.getRewardRules.mockResolvedValue([rule(), rule({ ruleId: 10, name: '한 달 개근 +50점', metric: 'PERFECT_MONTH', points: 50 })]);
    await render(<RewardRulesPanel storeId={1} />);
    const rows = await waitFor(() => {
      const found = [...document.querySelectorAll<HTMLElement>('[data-testid="reward-rule"]')];
      return found.length === 2 && found;
    });
    expect(textOf(rows[0])).toMatch(/^출석 3번마다 \+10점달마다 새로 세요이름: 간식/);
    expect(textOf(rows[1])).toMatch(/^한 달 개근 \+50점월 마감 때 적립/);
    expect(textOf(rows[1])).not.toContain('이름:');
  });

  it('자동 이름 규칙의 포인트를 바꾸면 이름도 새 내용으로', async () => {
    api.getRewardRules.mockResolvedValue([rule({ name: '출석 3번마다 +10점' })]);
    await render(<RewardRulesPanel storeId={1} />);
    const row = await waitFor(() => document.querySelector<HTMLElement>('[data-testid="reward-rule"]'));
    await click(button('포인트', row)!);
    await type(await waitFor(() => dialog()?.querySelector('textarea')), '20');
    await click(button('바꾸기', dialog()!)!);
    await waitFor(() => api.updateRewardRule.mock.calls.length === 1);
    expect(api.updateRewardRule.mock.calls[0][2]).toEqual({ name: '출석 3번마다 +20점', points: 20 });
  });

  it('빈 화면: "포인트 규칙을 먼저 만들어요" + 버튼은 원장·실장만', async () => {
    await render(<RewardRulesPanel storeId={1} />);
    let empty = await waitFor(emptyState);
    expect(textOf(empty)).toContain('포인트 규칙을 먼저 만들어요');
    expect(button('포인트 규칙 만들기', empty)).not.toBeNull();

    await render(<RewardRulesPanel storeId={1} canManage={false} />);
    empty = await waitFor(emptyState);
    expect(textOf(empty)).toContain('포인트 규칙을 먼저 만들어요');
    expect(empty.querySelector('button')).toBeNull();
  });
});

describe('교환 상품: 한 폼에서 만들기', () => {
  const fill = async (name = '간식 1개') => {
    await type(input('exchange-name'), name);
    await type(input('exchange-price'), '20');
    await type(input('exchange-valid-days'), '14');
  };

  it('쿠폰 종류를 만든 뒤 그 종류로 상품을 만든다 (원장에게 "쿠폰 종류"는 보이지 않는다)', async () => {
    await render(<ExchangeItemsPanel storeId={1} />);
    await waitFor(emptyState);
    expect(document.body.textContent).not.toContain('쿠폰 종류');
    await fill();
    await click(button('상품 추가')!);
    await waitFor(() => api.createExchangeItem.mock.calls.length === 1);
    expect(api.createCouponTemplate).toHaveBeenCalledWith(1, { name: '간식 1개', description: '', validDays: 14, iconKey: undefined });
    expect(api.createExchangeItem).toHaveBeenCalledWith(1, { templateId: 3, price: 20 });
    expect(api.createCouponTemplate.mock.invocationCallOrder[0]).toBeLessThan(api.createExchangeItem.mock.invocationCallOrder[0]);
  });

  it('상품 만들기가 실패하면 다시 누를 때 만든 쿠폰 종류를 다시 쓴다. 값을 바꾸면 새로 만든다', async () => {
    api.createExchangeItem.mockRejectedValueOnce(apiError());
    await render(<ExchangeItemsPanel storeId={1} />);
    await waitFor(emptyState);
    await fill();
    await click(button('상품 추가')!);
    await waitFor(() => api.createExchangeItem.mock.calls.length === 1);

    await click(await waitFor(() => { const b = button('상품 추가'); return b && !b.disabled && b; }));
    await waitFor(() => api.createExchangeItem.mock.calls.length === 2);
    expect(api.createCouponTemplate).toHaveBeenCalledTimes(1);
    expect(api.createExchangeItem.mock.calls[1][1]).toEqual({ templateId: 3, price: 20 });

    // 성공한 뒤에는 기억을 지운다: 다음 상품은 새 쿠폰 종류
    api.createCouponTemplate.mockResolvedValueOnce(template(4));
    await fill('사탕');
    await click(await waitFor(() => { const b = button('상품 추가'); return b && !b.disabled && b; }));
    await waitFor(() => api.createExchangeItem.mock.calls.length === 3);
    expect(api.createCouponTemplate).toHaveBeenCalledTimes(2);
    expect(api.createExchangeItem.mock.calls[2][1]).toEqual({ templateId: 4, price: 20 });
  });

  it('기존 상품은 그대로 보인다', async () => {
    api.getExchangeItems.mockResolvedValue([item(), item({ itemId: 6, name: '치킨', price: 300, active: true, available: false })]);
    await render(<ExchangeItemsPanel storeId={1} />);
    const rows = await waitFor(() => {
      const found = [...document.querySelectorAll<HTMLElement>('[data-testid="exchange-item"]')];
      return found.length === 2 && found;
    });
    expect(textOf(rows[0])).toContain('간식 1개20점 · 바꾼 날부터 30일 동안 사용');
    expect(textOf(rows[1])).toContain('쿠폰이 꺼져 있음');
  });

  it('빈 화면: "교환 상품을 만들어요" + 버튼은 원장·실장만', async () => {
    await render(<ExchangeItemsPanel storeId={1} />);
    let empty = await waitFor(emptyState);
    expect(textOf(empty)).toContain('교환 상품을 만들어요');
    expect(button('교환 상품 만들기', empty)).not.toBeNull();

    await render(<ExchangeItemsPanel storeId={1} canManage={false} />);
    empty = await waitFor(emptyState);
    expect(empty.querySelector('button')).toBeNull();
    expect(document.querySelector('form')).toBeNull();
  });
});

describe('학생 포인트: 고르면 잔액 + 바꿀 수 있는 상품 버튼', () => {
  const points: StudentPoints = {
    studentId: 31, name: '김민준', balance: 30, ledger: [], coupons: [],
    progress: [{ ruleId: 9, name: '간식', iconKey: null, threshold: 3, period: 'MONTH', points: 10, count: 1, remaining: 2 }],
    nextItem: { itemName: '간식 1개', iconKey: 'SNACK', price: 20, pointsLeft: 0, attendancesLeft: null },
  };

  it('다음 목표 문구, 바꿀 수 있는 상품은 버튼, 모자라면 비활성 + 몇 점 더 필요. 누르면 확인 뒤 교환', async () => {
    api.getStudentBalances.mockResolvedValue([{ studentId: 31, name: '김민준', grade: 'E3', balance: 30 }]);
    api.getStudentPoints.mockResolvedValue(points);
    api.getExchangeItems.mockResolvedValue([item({ itemId: 6, name: '치킨', price: 300 }), item(),
      item({ itemId: 7, name: '꺼진 상품', price: 1, available: false })]);
    api.exchangePoints.mockResolvedValue({ code: 'ABCDE23456' });
    await render(<StudentPointsPanel storeId={1} />);
    await click(await waitFor(() => [...document.querySelectorAll('button[aria-pressed]')].find((b) => textOf(b).includes('김민준'))));

    const buttons = await waitFor(() => {
      const found = [...document.querySelectorAll<HTMLButtonElement>('[data-testid="exchange-buttons"] button')];
      return found.length === 2 && found;
    });
    expect(textOf(document.querySelector('[data-testid="next-goal"]')!)).toBe('간식 1개로 바꿀 수 있어요!');
    expect(textOf(document.querySelector('[data-testid="point-progress"]')!)).toContain('출석 3번마다 +10점 · 2번 더');
    expect(buttons.map(textOf)).toEqual(['간식 1개 · 20점 바꾸기', '치킨 · 300점 (270점 더 필요)']);
    expect(buttons[0].disabled).toBe(false);
    expect(buttons[1].disabled).toBe(true);

    await click(buttons[0]);
    expect(textOf(await waitFor(dialog))).toContain('김민준 학생의 포인트로 간식 1개를 바꿀까요?');
    await click(button('바꾸기', dialog()!)!);
    await waitFor(() => api.exchangePoints.mock.calls.length === 1);
    expect(api.exchangePoints).toHaveBeenCalledWith(1, 31, 5);
    await waitFor(() => document.body.textContent?.includes('교환했어요. 쿠폰 번호'));
  });
});
