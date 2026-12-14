// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '@/api/client';
import type { PayrollRow } from '@/api/payroll';
import { MyPayrollCard } from '@/components/payroll/my-payroll-card';
import { cleanup, render, textOf, waitFor } from '@/test/dom';

const api = vi.hoisted(() => ({ getMyPayroll: vi.fn() }));
vi.mock('@/api/payroll', async (original) => ({ ...(await original<typeof import('@/api/payroll')>()), ...api }));
const navigate = vi.hoisted(() => vi.fn());
vi.mock('react-router', async (original) => ({ ...(await original<typeof import('react-router')>()), useNavigate: () => navigate }));

const ROW: PayrollRow = {
  memberId: 7, memberName: '김직원', memberStatus: 'ACTIVE', deductionType: 'NONE', workMinutes: 480,
  estimatedMinutes: 240, overtimeMinutes: 0, nightMinutes: 0, holidayMinutes: 0, holidayOver8Minutes: 0,
  weeklyHolidayMinutes: 0, estimated: true,
  amounts: { basePay: 82560, weeklyHolidayPay: 0, overtimePay: 0, nightPay: 0, holidayPay: 0, grossPay: 82560,
    incomeTax: 0, localIncomeTax: 0, nationalPension: 0, healthInsurance: 0, longTermCare: 0, employmentInsurance: 0,
    totalDeduction: 0, netPay: 82560 },
  lines: [{ item: 'BASE', minutes: 480, hourlyWage: 10320, multiplier: 1, base: null, rate: null, amount: 82560, note: '8시간 × 10,320원' }],
  warnings: ['MISSING_CLOCK_OUT_ESTIMATED'], excludedItems: ['PUBLIC_HOLIDAY_PAID_LEAVE'],
};

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date('2026-12-14T03:00:00Z'));
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.clearAllMocks();
});

describe('이번 달 예상 급여 카드 (jsdom)', () => {
  it('금액·필수 안내·추정·반영 안 된 항목을 보인다', async () => {
    api.getMyPayroll.mockResolvedValue(ROW);
    await render(<MyPayrollCard storeId={1} refreshKey={0} />);

    const card = await waitFor(() => document.querySelector('[data-testid="my-payroll"]'));
    expect(api.getMyPayroll).toHaveBeenCalledWith(1, '2026-12');
    expect(textOf(document.body)).toContain('2026년 12월 예상 급여');
    expect(textOf(card.querySelector('[data-testid="my-payroll-amount"]')!)).toContain('82,560원');
    expect(textOf(card)).toContain('근태 기록 기준 예상 금액이에요. 실제 지급액은 사장님이 확정한 명세서를 확인하세요.');
    expect(textOf(card.querySelector('[data-testid="my-payroll-estimated"]')!)).toContain('추정 4시간');
    expect(textOf(card.querySelector('[data-testid="my-payroll-excluded"]')!)).toContain('쉬는 공휴일의 유급휴일 임금');
    expect(textOf(card)).toContain('휴게는 가산 없는 시간에 쉰 것으로 계산해요.');
  });

  it('3.3%면 실지급과 안내 문구', async () => {
    api.getMyPayroll.mockResolvedValue({
      ...ROW, deductionType: 'BUSINESS_INCOME',
      amounts: { ...ROW.amounts!, incomeTax: 2470, localIncomeTax: 240, totalDeduction: 2710, netPay: 79850 },
    });
    await render(<MyPayrollCard storeId={1} refreshKey={0} />);

    const card = await waitFor(() => document.querySelector('[data-testid="my-payroll"]'));
    expect(textOf(card.querySelector('[data-testid="my-payroll-amount"]')!)).toContain('79,850원');
    expect(textOf(card)).toContain('근로계약을 맺은 직원은 보통 근로소득(4대보험)이 맞아요.');
  });

  it('매장이 공개를 끄면(Y004) 카드를 그리지 않고 다른 화면으로 보내지도 않는다', async () => {
    api.getMyPayroll.mockRejectedValue(new ApiError(403, 'Y004', '숨김'));
    await render(<MyPayrollCard storeId={1} refreshKey={0} />);

    await waitFor(() => api.getMyPayroll.mock.calls.length > 0);
    await waitFor(() => true);
    expect(document.querySelector('[data-testid="my-payroll"]')).toBeNull();
    expect(navigate).not.toHaveBeenCalled();
  });

  it('시급이 없으면(금액 null) 그리지 않는다', async () => {
    api.getMyPayroll.mockResolvedValue({ ...ROW, amounts: null, warnings: ['WAGE_NOT_SET'] });
    await render(<MyPayrollCard storeId={1} refreshKey={0} />);

    await waitFor(() => api.getMyPayroll.mock.calls.length > 0);
    await waitFor(() => true);
    expect(document.querySelector('[data-testid="my-payroll"]')).toBeNull();
  });
});
