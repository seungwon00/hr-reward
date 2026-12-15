import type { MyStore } from '@/api/store';
import { termsFor } from '@/lib/orgTerms';
import { canManageStore } from '@/lib/storeRole';

// 매장 하위 화면 상단 메뉴. 알바 매장은 근무 중심, 학원은 학생 중심 (원장·실장).
// 학원의 "강사 관리"는 기존 근무표·출퇴근·급여·쿠폰 화면을 묶은 메뉴라, 그 화면에 있으면 아래 줄에 하위 탭을 보여 준다

export type Section =
  | 'work' | 'schedules' | 'attendance' | 'coupons' | 'payroll' | 'manage'
  | 'today' | 'students' | 'classes' | 'points' | 'my-classes';

export interface NavItem {
  key: Section | 'staff';
  label: string;
  path: string;
  current: boolean;
}

const STAFF_SECTIONS: Section[] = ['work', 'schedules', 'attendance', 'payroll', 'coupons'];

const item = (key: NavItem['key'], label: string, path: string, current: boolean): NavItem => ({ key, label, path, current });

/** primary: 윗줄 메뉴, secondary: 학원 "강사 관리" 아래 탭 (그 화면에 있을 때만) */
export function storeNav(store: MyStore, current: Section): { primary: NavItem[]; secondary: NavItem[] | null } {
  const manageable = canManageStore(store.role, store.status);
  const owner = store.role === 'OWNER';
  const terms = termsFor(store.type);
  const is = (s: Section) => s === current;

  if (store.type !== 'ACADEMY') {
    // label: 관리자에게 "쿠폰 관리", 직원에게 "내 쿠폰". 급여는 시급·인건비가 OWNER 전용이라 사장님에게만 "급여"
    const all = [
      item('work', '근무', 'work', is('work')),
      ...(manageable ? [item('schedules', '근무표', 'schedules', is('schedules')),
        item('attendance', '출퇴근 현황', 'attendance', is('attendance'))] : []),
      item('coupons', manageable ? '쿠폰 관리' : '내 쿠폰', 'coupons', is('coupons')),
      item('payroll', owner ? '급여' : '내 명세서', 'payroll', is('payroll')),
      ...(manageable ? [item('manage', `${terms.org} 관리`, 'manage', is('manage'))] : []),
    ];
    return { primary: all, secondary: null };
  }

  if (!manageable) {
    // 강사: 내 근무가 첫 화면, 담당 반 학생 조회
    return {
      primary: [
        item('work', '내 근무', 'work', is('work')),
        item('my-classes', '담당 반', 'my-classes', is('my-classes')),
        item('coupons', '내 쿠폰', 'coupons', is('coupons')),
        item('payroll', '내 명세서', 'payroll', is('payroll')),
      ],
      secondary: null,
    };
  }

  const inStaff = STAFF_SECTIONS.includes(current);
  return {
    primary: [
      item('today', '오늘 출석', 'today', is('today')),
      item('students', '학생', 'students', is('students')),
      item('classes', '반·시간표', 'classes', is('classes')),
      item('points', '포인트', 'points', is('points')),
      item('staff', `${terms.member} 관리`, 'schedules', inStaff),
      item('manage', `${terms.org} 관리`, 'manage', is('manage')),
    ],
    secondary: inStaff ? [
      item('schedules', '근무표', 'schedules', is('schedules')),
      item('attendance', '출퇴근 현황', 'attendance', is('attendance')),
      item('payroll', owner ? '급여' : '내 명세서', 'payroll', is('payroll')),
      item('coupons', '쿠폰 관리', 'coupons', is('coupons')),
      item('work', '내 근무', 'work', is('work')),
    ] : null,
  };
}

/** 학원 원장·실장이 처음 들어가는 화면 (매장 선택 카드의 첫 링크) */
export const homePathOf = (store: MyStore) =>
  store.type === 'ACADEMY' && canManageStore(store.role, store.status) ? 'today' : 'work';
