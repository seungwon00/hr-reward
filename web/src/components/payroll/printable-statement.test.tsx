// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { PayStatement } from '@/api/payroll';
import { PrintableStatement } from '@/components/payroll/printable-statement';
import { statementFileTitle } from '@/lib/payroll';
import { button, cleanup, click, render, textOf } from '@/test/dom';

const STATEMENT: PayStatement = {
  statementId: 3, storeName: '카페 한빛', employeeNumber: 42, memberName: '김직원',
  periodStart: '2026-12-01', periodEnd: '2026-12-31', payDate: '2027-01-10', issuedAt: '2027-01-05T10:00:00',
  cancelled: false, workforceSize: 'UNDER_FIVE', deductionType: 'NONE',
  hours: { workMinutes: 240, estimatedMinutes: 0, overtimeMinutes: 0, nightMinutes: 0, holidayMinutes: 0,
    holidayOver8Minutes: 0, weeklyHolidayMinutes: 0 },
  payItems: { basePay: 41280, weeklyHolidayPay: 0, overtimePay: 0, nightPay: 0, holidayPay: 0 },
  grossPay: 41280,
  deductions: { incomeTax: 0, localIncomeTax: 0, nationalPension: 0, healthInsurance: 0, longTermCare: 0,
    employmentInsurance: 0 },
  totalDeduction: 0, netPay: 41280, estimated: false, insuranceRatesProvisional: false, excludedItems: [],
  lines: [{ item: 'BASE', minutes: 240, hourlyWage: 10320, multiplier: 1, base: null, rate: null, amount: 41280, note: '4시간 × 10,320원' }],
};

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  document.title = '';
});

describe('명세서 인쇄 / PDF 저장 (jsdom)', () => {
  it('버튼 문구와 PDF 안내, 누르면 브라우저 인쇄', async () => {
    const print = vi.spyOn(window, 'print').mockImplementation(() => {});
    await render(<PrintableStatement statement={STATEMENT} />);

    const printButton = button('인쇄 / PDF 저장');
    expect(printButton).not.toBeNull();
    expect(button('인쇄하기')).toBeNull();
    expect(textOf(document.querySelector('[data-testid="pdf-hint"]')!))
      .toBe("인쇄 창에서 'PDF로 저장'을 고르면 파일로 받을 수 있어요");
    await click(printButton!);
    expect(print).toHaveBeenCalledOnce();
  });

  it('보는 동안 제목이 "임금명세서_{성명}_{YYYY-MM}", 떠나면 원래 제목', async () => {
    document.title = 'HR Reward';
    await render(<PrintableStatement statement={STATEMENT} />);
    expect(document.title).toBe('임금명세서_김직원_2026-12');

    // 화면을 떠나면(언마운트) 원래 제목
    cleanup();
    expect(document.title).toBe('HR Reward');
  });
});

describe('PDF 파일 이름', () => {
  it('파일 이름에 못 쓰는 글자는 빼고 공백은 _', () => {
    expect(statementFileTitle({ memberName: '김/직원:*', periodStart: '2026-12-01' })).toBe('임금명세서_김직원_2026-12');
    expect(statementFileTitle({ memberName: ' 박 사장 ', periodStart: '2027-02-01' })).toBe('임금명세서_박_사장_2027-02');
  });
});
