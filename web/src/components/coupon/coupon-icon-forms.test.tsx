// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { Coupon, CouponTemplate } from '@/api/coupon';
import type { ExchangeItem, RewardRule, StudentPoints } from '@/api/studentPoints';
import { ExchangeItemsPanel } from '@/components/academy/exchange-items-panel';
import { RewardRulesPanel } from '@/components/academy/reward-rules-panel';
import { StudentPointsPanel } from '@/components/academy/student-points-panel';
import { IssuedPanel } from '@/components/coupon/issued-panel';
import { CouponGroupCard } from '@/components/coupon/my-coupons';
import { TemplatePanel } from '@/components/coupon/template-panel';
import { groupCoupons } from '@/lib/coupon';
import { KioskResult } from '@/pages/KioskPage';
import { button, cleanup, click, dialog, render, type, waitFor } from '@/test/dom';
import { markup } from '@/test/markup';

// 아이콘 웹 (ui-refresh 12장 PR 3b): 쿠폰 종류·보상 규칙 만들기·수정의 iconKey 전송과 화면별 아이콘 표시

const api = vi.hoisted(() => ({
  getCouponTemplates: vi.fn(), createCouponTemplate: vi.fn(), updateCouponTemplate: vi.fn(), searchCoupons: vi.fn(),
  getRewardRules: vi.fn(), createRewardRule: vi.fn(), updateRewardRule: vi.fn(), getExchangeItems: vi.fn(),
  getStudentBalances: vi.fn(), getStudentPoints: vi.fn(), getMembers: vi.fn(),
}));
vi.mock('@/api/coupon', async (original) => ({
  ...(await original<typeof import('@/api/coupon')>()),
  getCouponTemplates: api.getCouponTemplates, createCouponTemplate: api.createCouponTemplate,
  updateCouponTemplate: api.updateCouponTemplate, searchCoupons: api.searchCoupons,
}));
vi.mock('@/api/studentPoints', async (original) => ({
  ...(await original<typeof import('@/api/studentPoints')>()),
  getRewardRules: api.getRewardRules, createRewardRule: api.createRewardRule, updateRewardRule: api.updateRewardRule,
  getExchangeItems: api.getExchangeItems, getStudentBalances: api.getStudentBalances, getStudentPoints: api.getStudentPoints,
}));
vi.mock('@/api/store', async (original) => ({ ...(await original<typeof import('@/api/store')>()), getMembers: api.getMembers }));

const template = (over: Partial<CouponTemplate> = {}): CouponTemplate => ({
  templateId: 3, name: '커피', description: null, iconKey: 'COFFEE', validDays: 30, active: true,
  createdAt: '2030-01-01T00:00:00', ...over,
});
const rule = (over: Partial<RewardRule> = {}): RewardRule => ({
  ruleId: 9, name: '간식', iconKey: 'SNACK', metric: 'ATTENDANCE_DAYS', threshold: 10, period: 'MONTH', points: 100,
  active: true, ...over,
});
const coupon = (over: Partial<Coupon> = {}): Coupon => ({
  couponId: 1, memberId: 2, memberName: '박직원', studentId: null, studentName: null, templateId: 3, code: 'ABCDE23456',
  name: '커피', description: null, iconKey: 'COFFEE', source: 'MANUAL', reason: null, status: 'AVAILABLE',
  issuedAt: '2030-12-03T15:00:00', expiresAt: '2030-12-10T00:00:00', lastValidDate: '2030-12-09', daysLeft: 6,
  issuedByName: '사장', usedAt: null, usedByName: null, cancelledAt: null, cancelledByName: null, cancelReason: null, ...over,
});
const item = (over: Partial<ExchangeItem> = {}): ExchangeItem => ({
  itemId: 5, templateId: 3, name: '과자 1봉', description: null, iconKey: 'SNACK', validDays: 30, price: 50, active: true,
  available: true, ...over,
});

const radio = (label: string, scope: ParentNode = document) =>
  [...scope.querySelectorAll<HTMLButtonElement>('[role="radio"]')].find((r) => r.getAttribute('aria-label') === label)!;
const iconKeys = (scope: ParentNode = document) =>
  [...scope.querySelectorAll('[data-coupon-icon]')].map((e) => e.getAttribute('data-coupon-icon'));

beforeEach(() => {
  api.getCouponTemplates.mockResolvedValue([template()]);
  api.updateCouponTemplate.mockResolvedValue(template());
  api.createCouponTemplate.mockResolvedValue(template());
  api.getRewardRules.mockResolvedValue([rule()]);
  api.updateRewardRule.mockResolvedValue(rule());
  api.createRewardRule.mockResolvedValue(rule());
  api.getExchangeItems.mockResolvedValue([item()]);
  api.getMembers.mockResolvedValue([]);
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

async function openTemplateEditor() {
  await render(<TemplatePanel storeId={1} />);
  await click(await waitFor(() => button('수정')));
  return document.querySelector<HTMLFormElement>('[data-testid="template-form"]')!;
}
const submit = async (form: HTMLFormElement) => click(button('저장', form)!);

describe('쿠폰 종류 만들기·수정: 아이콘', () => {
  it('목록에 아이콘, 모르는 키는 기본 Ticket', async () => {
    api.getCouponTemplates.mockResolvedValue([template(), template({ templateId: 4, name: '옛 쿠폰', iconKey: 'UNKNOWN_KEY' })]);
    await render(<TemplatePanel storeId={1} />);
    await waitFor(() => document.querySelectorAll('[data-testid="coupon-template"]').length === 2);
    expect(iconKeys()).toEqual(['COFFEE', 'default-coupon']);
  });

  it('이름만 고치면 iconKey를 보내지 않는다 (서버가 그대로 둔다)', async () => {
    const form = await openTemplateEditor();
    await type(form.querySelector('input')!, '아메리카노');
    await submit(form);
    await waitFor(() => api.updateCouponTemplate.mock.calls.length === 1);
    const body = api.updateCouponTemplate.mock.calls[0][2];
    expect(body.name).toBe('아메리카노');
    expect('iconKey' in body && body.iconKey !== undefined).toBe(false);
    expect(JSON.parse(JSON.stringify(body))).not.toHaveProperty('iconKey');
  });

  it('"기본 아이콘"으로 지우면 iconKey: "", 다른 아이콘이면 그 키', async () => {
    let form = await openTemplateEditor();
    await click(radio('기본 아이콘 (쿠폰)', form));
    await submit(form);
    await waitFor(() => api.updateCouponTemplate.mock.calls.length === 1);
    expect(api.updateCouponTemplate.mock.calls[0][2].iconKey).toBe('');

    form = await openTemplateEditor();
    await click(radio('음료', form));
    await submit(form);
    await waitFor(() => api.updateCouponTemplate.mock.calls.length === 2);
    expect(api.updateCouponTemplate.mock.calls[1][2].iconKey).toBe('DRINK');
  });

  it('만들 때: 고르면 그 키, 안 고르면 iconKey 없이', async () => {
    await render(<TemplatePanel storeId={1} />);
    await click(await waitFor(() => button('쿠폰 종류 만들기')));
    let form = document.querySelector<HTMLFormElement>('[data-testid="template-form"]')!;
    await type(form.querySelector('input')!, '간식');
    await click(radio('간식', form));
    await submit(form);
    await waitFor(() => api.createCouponTemplate.mock.calls.length === 1);
    expect(api.createCouponTemplate.mock.calls[0][1]).toMatchObject({ name: '간식', iconKey: 'SNACK' });

    await click(await waitFor(() => button('쿠폰 종류 만들기')));
    form = document.querySelector<HTMLFormElement>('[data-testid="template-form"]')!;
    await type(form.querySelector('input')!, '음료');
    await submit(form);
    await waitFor(() => api.createCouponTemplate.mock.calls.length === 2);
    expect(JSON.parse(JSON.stringify(api.createCouponTemplate.mock.calls[1][1]))).not.toHaveProperty('iconKey');
  });
});

describe('보상 규칙 만들기·수정: 아이콘', () => {
  const renderRules = async () => {
    await render(<RewardRulesPanel storeId={1} />);
    return waitFor(() => document.querySelector<HTMLElement>('[data-testid="reward-rule"]'));
  };

  it('목록에 규칙 아이콘, 없거나 모르는 키는 기본 별', async () => {
    api.getRewardRules.mockResolvedValue([rule(), rule({ ruleId: 10, name: '개근', iconKey: null }),
      rule({ ruleId: 11, name: '옛 규칙', iconKey: 'UNKNOWN_KEY' })]);
    await renderRules();
    const rows = [...document.querySelectorAll('[data-testid="reward-rule"]')];
    expect(rows.flatMap((r) => iconKeys(r))).toEqual(['SNACK', 'default-rule', 'default-rule']);
  });

  it('이름만 바꾸면 iconKey를 보내지 않는다', async () => {
    const row = await renderRules();
    await click(button('이름', row)!);
    await type(await waitFor(() => dialog()?.querySelector('textarea')), '아이스크림');
    await click(button('바꾸기', dialog()!)!);
    await waitFor(() => api.updateRewardRule.mock.calls.length === 1);
    expect(api.updateRewardRule.mock.calls[0][2]).toEqual({ name: '아이스크림', points: 100 });
  });

  it('아이콘 고치기: 바꾸면 그 키, 지우면 "", 그대로 저장하면 요청하지 않는다', async () => {
    let row = await renderRules();
    await click(button('아이콘', row)!);
    let editor = row.querySelector<HTMLElement>('[data-testid="rule-icon-editor"]')!;
    await click(button('저장', editor)!);
    expect(api.updateRewardRule).not.toHaveBeenCalled();
    expect(row.querySelector('[data-testid="rule-icon-editor"]')).toBeNull();

    await click(button('아이콘', row)!);
    editor = row.querySelector<HTMLElement>('[data-testid="rule-icon-editor"]')!;
    await click(radio('아이스크림', editor));
    await click(button('저장', editor)!);
    await waitFor(() => api.updateRewardRule.mock.calls.length === 1);
    expect(api.updateRewardRule.mock.calls[0][2]).toEqual({ name: '간식', points: 100, iconKey: 'ICE_CREAM' });

    row = await waitFor(() => document.querySelector<HTMLElement>('[data-testid="reward-rule"]'));
    await click(button('아이콘', row)!);
    editor = await waitFor(() => row.querySelector<HTMLElement>('[data-testid="rule-icon-editor"]'));
    await click(radio('기본 아이콘 (별)', editor));
    await click(button('저장', editor)!);
    await waitFor(() => api.updateRewardRule.mock.calls.length === 2);
    expect(api.updateRewardRule.mock.calls[1][2]).toEqual({ name: '간식', points: 100, iconKey: '' });
  });

  it('만들 때 고른 아이콘을 보낸다', async () => {
    await renderRules();
    await type(document.querySelector<HTMLInputElement>('#rule-name')!, '아이스크림');
    const create = document.querySelector('form')!;
    await click(radio('아이스크림', create));
    await click(button('규칙 추가', create)!);
    await waitFor(() => api.createRewardRule.mock.calls.length === 1);
    expect(api.createRewardRule.mock.calls[0][1]).toMatchObject({ name: '아이스크림', iconKey: 'ICE_CREAM' });
  });
});

describe('아이콘이 보이는 곳 (ui-refresh 6.4)', () => {
  it('교환 상품: 쿠폰 종류 아이콘', async () => {
    await render(<ExchangeItemsPanel storeId={1} />);
    await waitFor(() => document.body.textContent?.includes('과자 1봉'));
    expect(iconKeys()).toEqual(['SNACK']);
  });

  it('학생 포인트 상세: 규칙 진행(규칙 아이콘)·교환한 쿠폰(쿠폰 종류 아이콘)', async () => {
    api.getStudentBalances.mockResolvedValue([{ studentId: 31, name: '김민준', grade: 'E3', balance: 120 }]);
    api.getStudentPoints.mockResolvedValue({
      studentId: 31, name: '김민준', balance: 120, ledger: [], nextItem: null,
      progress: [{ ruleId: 9, name: '간식', iconKey: null, threshold: 10, period: 'MONTH', points: 100, count: 3, remaining: 7 }],
      coupons: [coupon({ studentId: 31, studentName: '김민준', memberId: null, memberName: null, iconKey: 'CANDY', source: 'EXCHANGE' })],
    } satisfies StudentPoints);
    await render(<StudentPointsPanel storeId={1} />);
    await click(await waitFor(() => [...document.querySelectorAll('button[aria-pressed]')].find((b) => b.textContent?.includes('김민준'))));
    const progress = await waitFor(() => document.querySelector('[data-testid="point-progress"]'));
    expect(iconKeys(progress)).toEqual(['default-rule']);
    expect(iconKeys()).toContain('CANDY');
  });

  it('지급 내역: 쿠폰마다 작은 아이콘', async () => {
    api.searchCoupons.mockResolvedValue({ items: [coupon(), coupon({ couponId: 2, iconKey: null })], page: 0, size: 20, totalElements: 2, totalPages: 1 });
    await render(<IssuedPanel storeId={1} myUserId={1} refreshKey={0} />);
    await waitFor(() => document.querySelectorAll('[data-testid="issued-coupon"]').length === 2);
    expect(iconKeys()).toEqual(['COFFEE', 'default-coupon']);
  });

  it('직원 쿠폰함: 카드 왼쪽 큰 아이콘 (장식, 이름은 글자로)', () => {
    const html = markup(<CouponGroupCard group={groupCoupons([coupon()])[0]} onOpen={() => {}} />);
    expect(html).toMatch(/data-testid="my-coupon"[^>]*><span aria-hidden="true" data-coupon-icon="COFFEE" class="[^"]*h-12 w-12/);
    expect(html).toContain('>커피');
  });

  it('태블릿: 교환 상품이 없으면 "+10점까지 N번" 옆에 규칙 아이콘 (없으면 별)', () => {
    const result = (iconKey: string | null) => markup(<KioskResult result={{
      studentName: '김민준', action: 'CHECK_IN', at: '2027-03-02T15:00:00',
      points: { earned: 0, balance: 120, nextReward: { ruleName: '간식', iconKey, remaining: 3, points: 10 }, nextItem: null },
    }} />);
    expect(result('SNACK')).toMatch(/data-coupon-icon="SNACK"[^>]*>.*?\+10점까지 3번 남았어요/s);
    expect(result(null)).toContain('data-coupon-icon="default-rule"');
  });

  it('태블릿: 다음 목표 교환 상품이 있으면 그 상품 아이콘', () => {
    const html = markup(<KioskResult result={{
      studentName: '김민준', action: 'CHECK_IN', at: '2027-03-02T15:00:00',
      points: { earned: 0, balance: 120, nextReward: { ruleName: '간식', iconKey: 'SNACK', remaining: 3, points: 10 },
        nextItem: { itemName: '사탕', iconKey: 'CANDY', price: 130, pointsLeft: 10, attendancesLeft: 1 } },
    }} />);
    expect(html).toMatch(/data-coupon-icon="CANDY"[^>]*>.*?사탕까지 10점 남았어요/s);
    expect(html).not.toContain('data-coupon-icon="SNACK"');
  });
});
