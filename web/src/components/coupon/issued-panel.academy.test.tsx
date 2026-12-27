// @vitest-environment jsdom
import { act } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { Coupon } from '@/api/coupon';
import { IssuedPanel } from '@/components/coupon/issued-panel';
import { OrgTermsProvider } from '@/components/ui/org-terms-provider';
import { redeemCodeLabel } from '@/lib/coupon';
import { termsFor } from '@/lib/orgTerms';
import { button, cleanup, render, textOf, waitFor } from '@/test/dom';

const api = vi.hoisted(() => ({ searchCoupons: vi.fn(), getMembers: vi.fn(), getStudents: vi.fn() }));
vi.mock('@/api/coupon', async (original) => ({ ...(await original<typeof import('@/api/coupon')>()), searchCoupons: api.searchCoupons }));
vi.mock('@/api/store', async (original) => ({ ...(await original<typeof import('@/api/store')>()), getMembers: api.getMembers }));
vi.mock('@/api/academy', async (original) => ({ ...(await original<typeof import('@/api/academy')>()), getStudents: api.getStudents }));

const STUDENT_COUPON: Coupon = {
  couponId: 7, memberId: null, memberName: null, studentId: 31, studentName: '김민준', templateId: 1, code: 'ABCDE12345',
  name: '과자 1봉', description: null, iconKey: null, source: 'EXCHANGE', reason: null, status: 'AVAILABLE', issuedAt: '2030-01-05T10:00:00',
  expiresAt: '2030-02-05T00:00:00', lastValidDate: '2030-02-04', daysLeft: 20, issuedByName: '원장', usedAt: null,
  usedByName: null, cancelledAt: null, cancelledByName: null, cancelReason: null,
};

const student = (studentId: number, name: string, status: 'ACTIVE' | 'LEFT') => ({
  studentId, name, grade: 'E3', status, pinIssuedAt: null, leftAt: null, purgeAfter: null, classes: [],
});

beforeEach(() => {
  api.searchCoupons.mockResolvedValue({ items: [STUDENT_COUPON], page: 0, size: 20, totalElements: 1, totalPages: 1 });
  api.getMembers.mockImplementation((_: number, status: string) => Promise.resolve(status === 'ACTIVE'
    ? [{ memberId: 5, userId: 9, name: '이강사', role: 'EMPLOYEE', status: 'ACTIVE' }] : []));
  api.getStudents.mockImplementation((_: number, filter: { status: string }) => Promise.resolve(filter.status === 'ACTIVE'
    ? [student(31, '김민준', 'ACTIVE')] : [student(32, '박서연', 'LEFT')]));
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

const renderAcademy = () => render(
  <OrgTermsProvider type="ACADEMY"><IssuedPanel storeId={1} myUserId={1} refreshKey={0} /></OrgTermsProvider>,
);

async function choose(select: HTMLSelectElement, value: string) {
  const setter = Object.getOwnPropertyDescriptor(HTMLSelectElement.prototype, 'value')!.set!;
  await act(async () => {
    setter.call(select, value);
    select.dispatchEvent(new Event('change', { bubbles: true }));
  });
}

describe('쿠폰 코드 입력 라벨', () => {
  it('학원은 강사·학생, 매장은 직원', () => {
    expect(redeemCodeLabel(termsFor('ACADEMY'))).toBe('강사·학생이 보여 준 쿠폰 코드');
    expect(redeemCodeLabel(termsFor('STORE'))).toBe('직원이 보여 준 쿠폰 코드');
  });
});

describe('학원 지급 내역의 학생 교환 쿠폰 (jsdom)', () => {
  it('받은 사람에 학생 이름, 지급 취소 대신 포인트 화면 안내', async () => {
    await renderAcademy();
    const row = await waitFor(() => document.querySelector<HTMLElement>('[data-testid="issued-coupon"]'));

    expect(textOf(document.body)).toContain('강사·학생이 보여 준 쿠폰 코드');
    expect(textOf(row)).toContain('김민준');
    expect(textOf(row)).toContain('과자 1봉');
    expect(button('지급 취소', row)).toBeNull();
    expect(button('사용 처리', row)).not.toBeNull();
    // 포인트·쿠폰의 첫 탭은 쿠폰 사용 처리라, 교환 취소 안내는 학생 포인트 탭을 바로 연다
    expect(row.querySelector('a')!.getAttribute('href')).toBe('/stores/1/points?tab=students');
  });

  it('필터에 강사와 수강·퇴원 학생이 있고, 학생을 고르면 studentId로 찾는다', async () => {
    await renderAcademy();
    const select = await waitFor(() => {
      const s = document.querySelector<HTMLSelectElement>('select[aria-label="받은 사람"]');
      return s && s.querySelectorAll('option').length === 4 ? s : null;
    });

    expect([...select.querySelectorAll('optgroup')].map((g) => g.label)).toEqual(['강사', '학생']);
    expect([...select.options].map((o) => o.text)).toEqual(['모든 강사·학생', '이강사', '김민준', '박서연 (퇴원)']);

    await choose(select, 's:31');
    await waitFor(() => api.searchCoupons.mock.calls.some(([, p]) => p.studentId === 31));
    expect(api.searchCoupons).toHaveBeenLastCalledWith(1, expect.objectContaining({ studentId: 31, memberId: undefined }));

    await choose(select, 'm:5');
    await waitFor(() => api.searchCoupons.mock.calls.some(([, p]) => p.memberId === 5));
    expect(api.searchCoupons).toHaveBeenLastCalledWith(1, expect.objectContaining({ memberId: 5, studentId: undefined }));
  });

  it('매장은 학생을 불러오지 않는다', async () => {
    await render(<IssuedPanel storeId={1} myUserId={1} refreshKey={0} />);
    await waitFor(() => document.querySelector('[data-testid="issued-coupon"]'));

    expect(api.getStudents).not.toHaveBeenCalled();
    expect(document.querySelector('select[aria-label="직원"]')).not.toBeNull();
  });
});
