// @vitest-environment jsdom
import { Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { FormerStore, PayStatement } from '@/api/payroll';
import type { MyStore, StoreType } from '@/api/store';
import PayStatementPage from '@/pages/PayStatementPage';
import { cleanup, render, textOf, waitFor } from '@/test/dom';

// #62: 임금명세서 화면 용어는 그 곳의 종류를 따른다 (예전엔 종류를 몰라 늘 매장 용어). 퇴사한 곳은 former-stores의 type

const api = vi.hoisted(() => ({ getMyStores: vi.fn(), getFormerStores: vi.fn(), getStatement: vi.fn(), getMe: vi.fn() }));
vi.mock('@/api/store', async (o) => ({ ...(await o<typeof import('@/api/store')>()), getMyStores: api.getMyStores }));
vi.mock('@/api/payroll', async (o) => ({
  ...(await o<typeof import('@/api/payroll')>()), getFormerStores: api.getFormerStores, getStatement: api.getStatement,
}));
vi.mock('@/api/user', () => ({ getMe: api.getMe }));

const STATEMENT = {
  statementId: 3, storeName: '한빛', employeeNumber: 42, memberName: '김강사',
  periodStart: '2026-12-01', periodEnd: '2026-12-31', payDate: '2027-01-10', issuedAt: '2027-01-05T10:00:00',
  cancelled: true, workforceSize: 'UNDER_FIVE', deductionType: 'NONE',
  hours: { workMinutes: 240, estimatedMinutes: 0, overtimeMinutes: 0, nightMinutes: 0, holidayMinutes: 0,
    holidayOver8Minutes: 0, weeklyHolidayMinutes: 0 },
  payItems: { basePay: 41280, weeklyHolidayPay: 0, overtimePay: 0, nightPay: 0, holidayPay: 0 },
  grossPay: 41280,
  deductions: { incomeTax: 0, localIncomeTax: 0, nationalPension: 0, healthInsurance: 0, longTermCare: 0, employmentInsurance: 0 },
  totalDeduction: 0, netPay: 41280, estimated: false, insuranceRatesProvisional: false, excludedItems: [],
  lines: [{ item: 'BASE', minutes: 240, hourlyWage: 10320, multiplier: 1, base: null, rate: null, amount: 41280, note: '4시간 × 10,320원' }],
} satisfies PayStatement;

const myStore = (type: StoreType): MyStore => ({
  storeId: 1, name: '한빛', type, role: 'OWNER', status: 'ACTIVE', pendingCount: null, memberCount: null, availableCouponCount: null,
});
const former = (type: StoreType): FormerStore => ({ storeId: 1, name: '한빛', type, statementCount: 1 });

beforeEach(() => {
  api.getStatement.mockResolvedValue(STATEMENT);
  api.getMe.mockResolvedValue({ userId: 1, name: '김사장', email: 'a@example.com', emailVerified: true });
  api.getFormerStores.mockResolvedValue([]);
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

const open = async () => {
  await render(<Routes><Route path="/stores/:storeId/payroll/statements/:statementId" element={<PayStatementPage />} /></Routes>,
    { path: '/stores/1/payroll/statements/3' });
  return textOf(await waitFor(() => document.querySelector('[data-testid="pay-statement"]')));
};

describe('임금명세서 화면 용어 (#62)', () => {
  it('학원 원장님이 보면 학원 용어 (강사·학원 규모)', async () => {
    api.getMyStores.mockResolvedValue([myStore('ACADEMY')]);
    const text = await open();
    expect(text).toContain('강사에게는 보이지 않아요');
    expect(text).toContain('학원 규모');
  });

  it('매장은 그대로 매장 용어', async () => {
    api.getMyStores.mockResolvedValue([myStore('STORE')]);
    const text = await open();
    expect(text).toContain('직원에게는 보이지 않아요');
    expect(text).toContain('매장 규모');
  });

  it('퇴사한 학원의 명세서도 학원 용어 (former-stores의 type)', async () => {
    api.getMyStores.mockResolvedValue([]);
    api.getFormerStores.mockResolvedValue([former('ACADEMY')]);
    expect(await open()).toContain('학원 규모');
  });
});
