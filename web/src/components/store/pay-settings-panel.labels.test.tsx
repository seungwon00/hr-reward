// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ProfileForm } from '@/components/payroll/wage-panel';
import { PaySettingsForm } from '@/components/store/pay-settings-panel';
import { cleanup, click, render, textOf, waitFor } from '@/test/dom';

const api = vi.hoisted(() => ({ getPayProfile: vi.fn(), changePayProfile: vi.fn() }));
vi.mock('@/api/payroll', async (original) => ({ ...(await original<typeof import('@/api/payroll')>()), ...api }));

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

const labelText = (text: string) =>
  [...document.querySelectorAll('label')].find((l) => textOf(l) === text) ?? null;

/** input의 접근성 이름: aria-labelledby가 있으면 그 글자, 아니면 연결된 label의 글자 */
const accessibleName = (input: HTMLInputElement) => {
  const by = input.getAttribute('aria-labelledby');
  if (by) return by.split(' ').map((id) => textOf(document.getElementById(id)!)).join(' ');
  return [...(input.labels ?? [])].map((l) => textOf(l)).join(' ');
};

describe('급여 설정 라디오·체크박스 label (jsdom)', () => {
  it('매장 규모·공개 여부: 글자를 눌러도 고르고, 이름은 화면 문구, 설명은 따로', async () => {
    await render(<PaySettingsForm storeId={1}
      initial={{ workforceSize: null, payrollVisibleToEmployees: true, payDay: 10, payMonthOffset: 1 }} />);

    const five = document.querySelector<HTMLInputElement>('#workforce-FIVE_OR_MORE')!;
    expect(accessibleName(five)).toBe('5인 이상');
    expect(textOf(document.getElementById(five.getAttribute('aria-describedby')!)!)).toContain('50% 가산');
    await click(labelText('5인 이상')!);
    expect(five.checked).toBe(true);

    const visible = document.querySelector<HTMLInputElement>('#payroll-visible')!;
    expect(accessibleName(visible)).toBe('직원에게 이번 달 예상 급여 보여 주기');
    await click(labelText('직원에게 이번 달 예상 급여 보여 주기')!);
    expect(visible.checked).toBe(false);
  });

  it('공제 방식: 글자를 눌러도 고르고 3.3% 안내가 보인다', async () => {
    api.getPayProfile.mockResolvedValue({ memberId: 7, deductionType: 'NONE', weeklyHoliday: null });
    await render(<ProfileForm storeId={1} memberId={7} />);

    await waitFor(() => labelText('3.3% (사업소득)'));
    const radio = document.querySelector<HTMLInputElement>('#deduction-7-BUSINESS_INCOME')!;
    expect(accessibleName(radio)).toBe('3.3% (사업소득)');
    expect(accessibleName(document.querySelector<HTMLInputElement>('#deduction-7-NONE')!)).toBe('공제 없음');
    expect(accessibleName(document.querySelector<HTMLInputElement>('#deduction-7-SOCIAL_INSURANCE')!)).toBe('4대보험 (근사치)');

    await click(labelText('3.3% (사업소득)')!);
    expect(radio.checked).toBe(true);
    expect(textOf(document.querySelector('[data-testid="deduction-note"]')!)).toContain('근로소득(4대보험)');
  });
});
