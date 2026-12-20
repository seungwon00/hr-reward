// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import type { MyStore, StoreRole, StoreType } from '@/api/store';
import { StoreGroupTabs, StoreNav } from '@/components/store/store-nav';
import { button, cleanup, click, render, textOf, waitFor } from '@/test/dom';

const store = (type: StoreType, role: StoreRole): MyStore => ({
  storeId: 3, name: '한빛', type, role, status: 'ACTIVE', pendingCount: 0, memberCount: 1, availableCouponCount: null,
});

const bottom = () => document.querySelector<HTMLElement>('nav[data-bottom-nav]')!;
const slots = () => [...bottom().querySelectorAll(':scope > ul > li')].map((li) => textOf(li));

beforeEach(() => localStorage.setItem('hr-reward.menu-notice.v1', 'seen'));
afterEach(() => {
  cleanup();
  localStorage.clear();
});

describe('하단 탭 (jsdom, 설계 2.3)', () => {
  it('학원 원장: 5칸(앞 4개 + 더보기), 768px 이상과 인쇄에서는 숨김', async () => {
    await render(<StoreNav store={store('ACADEMY', 'OWNER')} current="students" />);

    expect(slots()).toEqual(['오늘', '학생', '반·시간표', '포인트·쿠폰', '더보기']);
    expect(bottom().className).toContain('md:hidden');
    expect(bottom().className).toContain('print:hidden');
    expect(bottom().querySelector('[aria-current="page"]')!.getAttribute('href')).toBe('/stores/3/students');
  });

  it('더보기를 누르면 시트에 나머지 메뉴와 내 일터', async () => {
    await render(<StoreNav store={store('ACADEMY', 'OWNER')} current="students" />);
    await click(button('더보기', bottom())!);
    const sheet = await waitFor(() => document.querySelector<HTMLElement>('[role="dialog"]'));

    expect(textOf(sheet)).toContain('더보기');
    // 시트 닫기 버튼의 화면 읽기용 이름 (sheet.tsx 공통)
    expect(button('닫기', sheet)).not.toBeNull();
    expect(textOf(sheet)).not.toContain('Close');
    expect([...sheet.querySelectorAll('a')].map((a) => [textOf(a), a.getAttribute('href')])).toEqual([
      ['강사', '/stores/3/schedules'], ['설정', '/stores/3/manage'], ['내 일터', '/stores'],
    ]);
  });

  it('더보기 안 화면에 있으면 더보기 칸이 현재 위치로 보인다', async () => {
    await render(<StoreNav store={store('STORE', 'OWNER')} current="payroll" />);
    expect(slots()).toEqual(['오늘', '근무표', '출퇴근', '쿠폰', '더보기']);
    expect(button('더보기', bottom())!.className).toContain('text-accent-strong');
  });

  it('직원·강사는 더보기 없이 그대로', async () => {
    await render(<StoreNav store={store('STORE', 'EMPLOYEE')} current="work" />);
    expect(slots()).toEqual(['내 근무', '내 쿠폰', '내 명세서']);
  });
});

describe('위쪽 메뉴와 묶음 화면 탭 (jsdom)', () => {
  it('매장 사장님: 오늘·출퇴근은 같은 화면의 다른 탭 주소', async () => {
    await render(<StoreNav store={store('STORE', 'OWNER')} current="today" />);
    const top = document.querySelector('nav[aria-label="한빛 메뉴"]')!;

    expect(top.className).toContain('md:flex');
    expect([...top.querySelectorAll('a')].map((a) => a.getAttribute('href'))).toEqual([
      '/stores/3/attendance?tab=today', '/stores/3/schedules', '/stores/3/attendance?tab=pending',
      '/stores/3/payroll', '/stores/3/coupons', '/stores/3/manage',
    ]);
    expect(top.querySelector('[aria-current="page"]')!.textContent).toBe('오늘');
  });

  it('메뉴(StoreNav)에는 묶음 탭이 없다: 탭은 제목 아래 StoreGroupTabs', async () => {
    await render(<StoreNav store={store('ACADEMY', 'MANAGER')} current="coupons" />);
    expect(document.querySelector('nav[aria-label="강사 화면"]')).toBeNull();
  });

  it('학원 실장이 강사 쿠폰 화면이면 강사 묶음 탭(기존 URL), 2단 메뉴 줄은 없다', async () => {
    await render(<StoreGroupTabs store={store('ACADEMY', 'MANAGER')} current="coupons" />);
    const tabs = document.querySelector('nav[aria-label="강사 화면"]')!;

    expect([...tabs.querySelectorAll('a')].map((a) => textOf(a))).toEqual(['근무표', '출퇴근', '내 명세서', '강사 쿠폰', '내 근무']);
    expect(tabs.querySelector('[aria-current="page"]')!.getAttribute('href')).toBe('/stores/3/coupons');
    expect(document.querySelector('nav[aria-label="강사 관리 메뉴"]')).toBeNull();
  });

  it('매장 매니저 내 근무·명세서 탭도 같은 규칙, 묶음 밖 화면이면 아무것도 없다', async () => {
    await render(<StoreGroupTabs store={store('STORE', 'MANAGER')} current="payroll" />);
    expect([...document.querySelectorAll('nav[aria-label="내 근무·명세서 화면"] a')].map((a) => textOf(a))).toEqual(['내 근무', '내 명세서']);

    await render(<StoreGroupTabs store={store('STORE', 'MANAGER')} current="schedules" />);
    expect(document.querySelector('nav')).toBeNull();
  });
});
