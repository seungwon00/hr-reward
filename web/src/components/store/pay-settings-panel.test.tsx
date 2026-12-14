// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest';
import { PaySettingsForm } from '@/components/store/pay-settings-panel';
import { button, cleanup, click, render, textOf, waitFor } from '@/test/dom';

const api = vi.hoisted(() => ({ changePaySettings: vi.fn() }));
vi.mock('@/api/payroll', async (original) => ({ ...(await original<typeof import('@/api/payroll')>()), ...api }));

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

const radio = (value: string) => document.querySelector<HTMLInputElement>(`input[type="radio"][value="${value}"]`)!;

describe('매장 급여 설정 (jsdom)', () => {
  it('매장 규모를 고르기 전에는 저장할 수 없고, 고르면 4개 값을 저장한다', async () => {
    api.changePaySettings.mockResolvedValue({
      workforceSize: 'FIVE_OR_MORE', payrollVisibleToEmployees: true, payDay: 10, payMonthOffset: 1,
    });
    await render(<PaySettingsForm storeId={1}
      initial={{ workforceSize: null, payrollVisibleToEmployees: true, payDay: 10, payMonthOffset: 1 }} />);

    expect(textOf(document.body)).toContain('아직 고르지 않았어요');
    expect(textOf(document.body)).toContain('다음 달 10일 지급');
    expect(button('저장')!.hasAttribute('disabled')).toBe(true);

    await click(radio('FIVE_OR_MORE'));
    expect(button('저장')!.hasAttribute('disabled')).toBe(false);
    await click(button('저장')!);

    await waitFor(() => api.changePaySettings.mock.calls.length > 0);
    expect(api.changePaySettings).toHaveBeenCalledWith(1, {
      workforceSize: 'FIVE_OR_MORE', payrollVisibleToEmployees: true, payDay: 10, payMonthOffset: 1,
    });
    await waitFor(() => document.querySelector('[role="status"]'));
    expect(textOf(document.body)).toContain('저장했어요.');
  });

  it('공개를 꺼도 확정 명세서는 보인다는 안내', async () => {
    await render(<PaySettingsForm storeId={1}
      initial={{ workforceSize: 'UNDER_FIVE', payrollVisibleToEmployees: false, payDay: 25, payMonthOffset: 0 }} />);

    expect(document.querySelector<HTMLInputElement>('#payroll-visible')!.checked).toBe(false);
    expect(textOf(document.body)).toContain('꺼도 마감 후 확정된 임금명세서는 직원에게 보여요');
    expect(textOf(document.body)).toContain('그 달 25일 지급');
  });
});
