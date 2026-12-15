import { describe, expect, it } from 'vitest';
import type { MyStore, StoreRole, StoreType } from '@/api/store';
import { homePathOf, storeNav } from '@/lib/storeNav';

const store = (type: StoreType, role: StoreRole): MyStore => ({
  storeId: 1, name: '한빛', type, role, status: 'ACTIVE', pendingCount: null, memberCount: null, availableCouponCount: null,
});
const labels = (items: { label: string }[] | null) => items?.map((i) => i.label) ?? null;

describe('storeNav', () => {
  it('알바 매장 메뉴는 그대로', () => {
    expect(labels(storeNav(store('STORE', 'OWNER'), 'work').primary))
      .toEqual(['근무', '근무표', '출퇴근 현황', '쿠폰 관리', '급여', '매장 관리']);
    expect(labels(storeNav(store('STORE', 'EMPLOYEE'), 'work').primary)).toEqual(['근무', '내 쿠폰', '내 명세서']);
    expect(storeNav(store('STORE', 'OWNER'), 'schedules').secondary).toBeNull();
  });

  it('학원 원장·실장은 학생 중심, 강사 관리 안에 근무표·출퇴근·급여·쿠폰', () => {
    const { primary, secondary } = storeNav(store('ACADEMY', 'OWNER'), 'schedules');
    expect(labels(primary)).toEqual(['오늘 출석', '학생', '반·시간표', '포인트', '강사 관리', '학원 관리']);
    expect(primary.find((i) => i.key === 'staff')).toMatchObject({ path: 'schedules', current: true });
    expect(labels(secondary)).toEqual(['근무표', '출퇴근 현황', '급여', '쿠폰 관리', '내 근무']);
    // 실장은 급여 대신 내 명세서
    expect(labels(storeNav(store('ACADEMY', 'MANAGER'), 'coupons').secondary)).toContain('내 명세서');
    // 학생 화면에서는 하위 탭이 없다
    expect(storeNav(store('ACADEMY', 'OWNER'), 'students').secondary).toBeNull();
  });

  it('학원 강사는 내 근무가 처음, 담당 반 조회', () => {
    expect(labels(storeNav(store('ACADEMY', 'EMPLOYEE'), 'work').primary)).toEqual(['내 근무', '담당 반', '내 쿠폰', '내 명세서']);
  });

  it('첫 화면: 학원 원장·실장은 오늘 출석, 나머지는 근무', () => {
    expect(homePathOf(store('ACADEMY', 'MANAGER'))).toBe('today');
    expect(homePathOf(store('ACADEMY', 'EMPLOYEE'))).toBe('work');
    expect(homePathOf(store('STORE', 'OWNER'))).toBe('work');
  });
});
