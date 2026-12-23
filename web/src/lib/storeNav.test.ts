import { describe, expect, it } from 'vitest';
import type { MyStore, StoreRole, StoreType } from '@/api/store';
import { bottomNav, homePathOf, storeNav } from '@/lib/storeNav';

const store = (type: StoreType, role: StoreRole): MyStore => ({
  storeId: 1, name: '한빛', type, role, status: 'ACTIVE', pendingCount: null, memberCount: null, availableCouponCount: null,
});
const labels = (items: { label: string }[] | null) => items?.map((i) => i.label) ?? null;
const paths = (items: { path: string }[] | null) => items?.map((i) => i.path) ?? null;

// 설계 docs/design/ui-refresh.md 2.2(역할별 메뉴)·2.3(하단 탭 앞 4개 + 더보기)
describe('storeNav: 역할 6종 메뉴', () => {
  it('학원 원장', () => {
    const { items } = storeNav(store('ACADEMY', 'OWNER'), 'today');
    expect(labels(items)).toEqual(['오늘', '학생', '수업·시간표', '포인트·쿠폰', '강사', '설정']);
    expect(paths(items)).toEqual(['today', 'students', 'classes', 'points', 'schedules', 'manage']);
    expect(labels(items.find((i) => i.key === 'staff')!.tabs)).toEqual(['근무표', '출퇴근', '급여', '강사 쿠폰']);
  });

  it('학원 실장: 강사 안 탭에 내 명세서·내 근무', () => {
    const { items } = storeNav(store('ACADEMY', 'MANAGER'), 'today');
    expect(labels(items)).toEqual(['오늘', '학생', '수업·시간표', '포인트·쿠폰', '강사', '설정']);
    expect(labels(items.find((i) => i.key === 'staff')!.tabs)).toEqual(['근무표', '출퇴근', '내 명세서', '강사 쿠폰', '내 근무']);
  });

  it('학원 강사', () => {
    const { items } = storeNav(store('ACADEMY', 'EMPLOYEE'), 'work');
    expect(labels(items)).toEqual(['내 근무', '담당 수업', '내 쿠폰', '내 명세서']);
    expect(paths(items)).toEqual(['work', 'my-classes', 'coupons', 'payroll']);
  });

  it('매장 사장님: 오늘은 오늘 요약(today), 출퇴근은 출퇴근 화면', () => {
    const { items } = storeNav(store('STORE', 'OWNER'), 'today');
    expect(labels(items)).toEqual(['오늘', '근무표', '출퇴근', '급여', '쿠폰', '설정']);
    expect(paths(items)).toEqual(['today', 'schedules', 'attendance', 'payroll', 'coupons', 'manage']);
  });

  it('매장 매니저: 내 근무·명세서를 한 메뉴로 묶고 work·payroll을 탭으로 오간다 (D9)', () => {
    const { items } = storeNav(store('STORE', 'MANAGER'), 'today');
    expect(labels(items)).toEqual(['오늘', '근무표', '출퇴근', '쿠폰', '내 근무·명세서', '설정']);
    expect(paths(items)).toEqual(['today', 'schedules', 'attendance', 'coupons', 'work', 'manage']);
    expect(labels(items.find((i) => i.key === 'mine')!.tabs)).toEqual(['일정·기록', '명세서']);
    expect(paths(items.find((i) => i.key === 'mine')!.tabs)).toEqual(['work', 'payroll']);
  });

  it('매장 직원', () => {
    expect(labels(storeNav(store('STORE', 'EMPLOYEE'), 'work').items)).toEqual(['내 근무', '내 쿠폰', '내 명세서']);
  });

  it('어느 역할도 메뉴가 6개를 넘지 않는다', () => {
    for (const type of ['STORE', 'ACADEMY'] as const) {
      for (const role of ['OWNER', 'MANAGER', 'EMPLOYEE'] as const) {
        expect(storeNav(store(type, role), 'work').items.length).toBeLessThanOrEqual(6);
      }
    }
  });
});

describe('storeNav: 지금 화면 표시와 묶음 메뉴의 페이지 탭', () => {
  it('학원 강사 묶음 화면이면 강사 메뉴가 현재이고, 페이지 탭은 기존 URL로', () => {
    const { items, tabs } = storeNav(store('ACADEMY', 'OWNER'), 'attendance');
    expect(items.find((i) => i.key === 'staff')!.current).toBe(true);
    expect(paths(tabs)).toEqual(['schedules', 'attendance', 'payroll', 'coupons']);
    expect(tabs!.find((t) => t.current)!.key).toBe('attendance');
  });

  it('묶음 밖 화면에서는 페이지 탭이 없다', () => {
    expect(storeNav(store('ACADEMY', 'OWNER'), 'students').tabs).toBeNull();
    expect(storeNav(store('STORE', 'OWNER'), 'schedules').tabs).toBeNull();
  });

  it('매장: 오늘 요약이면 "오늘", 출퇴근 화면이면 "출퇴근"이 현재', () => {
    const current = (section: 'today' | 'attendance') =>
      storeNav(store('STORE', 'OWNER'), section).items.filter((i) => i.current).map((i) => i.label);
    expect(current('today')).toEqual(['오늘']);
    expect(current('attendance')).toEqual(['출퇴근']);
  });

  it('매장 매니저가 내 명세서 화면이면 내 근무·명세서 탭', () => {
    const { tabs } = storeNav(store('STORE', 'MANAGER'), 'payroll');
    expect(labels(tabs)).toEqual(['일정·기록', '명세서']);
    expect(tabs!.find((t) => t.current)!.path).toBe('payroll');
  });
});

describe('bottomNav: 앞 4개 + 더보기', () => {
  const split = (type: StoreType, role: StoreRole) => {
    const { tabs, more } = bottomNav(storeNav(store(type, role), 'work').items);
    return { tabs: labels(tabs), more: labels(more) };
  };

  it('학원 원장·실장: 오늘·학생·수업·시간표·포인트·쿠폰 + 더보기(강사, 설정)', () => {
    expect(split('ACADEMY', 'OWNER')).toEqual({ tabs: ['오늘', '학생', '수업·시간표', '포인트·쿠폰'], more: ['강사', '설정'] });
    expect(split('ACADEMY', 'MANAGER')).toEqual({ tabs: ['오늘', '학생', '수업·시간표', '포인트·쿠폰'], more: ['강사', '설정'] });
  });

  it('매장 사장님: 오늘·근무표·출퇴근·쿠폰 + 더보기(급여, 설정)', () => {
    expect(split('STORE', 'OWNER')).toEqual({ tabs: ['오늘', '근무표', '출퇴근', '쿠폰'], more: ['급여', '설정'] });
  });

  it('매장 매니저: 오늘·근무표·출퇴근·쿠폰 + 더보기(내 근무·명세서, 설정)', () => {
    expect(split('STORE', 'MANAGER')).toEqual({ tabs: ['오늘', '근무표', '출퇴근', '쿠폰'], more: ['내 근무·명세서', '설정'] });
  });

  it('직원·강사는 4개 이하라 더보기 없음', () => {
    expect(split('STORE', 'EMPLOYEE')).toEqual({ tabs: ['내 근무', '내 쿠폰', '내 명세서'], more: [] });
    expect(split('ACADEMY', 'EMPLOYEE')).toEqual({ tabs: ['내 근무', '담당 수업', '내 쿠폰', '내 명세서'], more: [] });
  });
});

describe('homePathOf: 첫 화면', () => {
  it('학원 원장·실장·매장 사장님·매니저는 오늘(today), 나머지는 내 근무', () => {
    expect(homePathOf(store('ACADEMY', 'OWNER'))).toBe('today');
    expect(homePathOf(store('ACADEMY', 'MANAGER'))).toBe('today');
    expect(homePathOf(store('ACADEMY', 'EMPLOYEE'))).toBe('work');
    expect(homePathOf(store('STORE', 'OWNER'))).toBe('today');
    expect(homePathOf(store('STORE', 'MANAGER'))).toBe('today');
    expect(homePathOf(store('STORE', 'EMPLOYEE'))).toBe('work');
  });

  it('승인 전이면 관리자 역할이어도 내 근무', () => {
    expect(homePathOf({ ...store('STORE', 'MANAGER'), status: 'PENDING' })).toBe('work');
  });
});
