import type { MyStore } from '@/api/store';
import { termsFor } from '@/lib/orgTerms';
import { canManageStore } from '@/lib/storeRole';

// 매장 하위 화면 메뉴 (설계 docs/design/ui-refresh.md 2장). 메뉴는 여기 한 곳에서만 정한다.
// 1단 메뉴만 쓰고, 여러 기존 화면을 묶은 메뉴(학원 "강사", 매장 매니저 "내 근무·명세서")는
// 그 화면에 있을 때 페이지 안 탭(tabs)으로 기존 URL을 오간다.
// 모바일 하단 탭은 bottom인 항목(앞 4개) + 나머지를 담는 "더보기"

export type Section =
  | 'work' | 'schedules' | 'attendance' | 'coupons' | 'payroll' | 'manage'
  | 'today' | 'students' | 'classes' | 'points' | 'my-classes';

/** 묶음 메뉴 안의 페이지 탭 (기존 화면 하나) */
export interface NavTab {
  key: Section;
  label: string;
  /** /stores/{id}/ 뒤에 붙는 경로 (쿼리 포함 가능) */
  path: string;
  current: boolean;
}

export interface NavItem {
  key: Section | 'staff' | 'mine';
  label: string;
  /** /stores/{id}/ 뒤에 붙는 경로 (쿼리 포함 가능) */
  path: string;
  current: boolean;
  /** 모바일 하단 탭 앞 4개에 들어가면 true, 아니면 "더보기" 시트 */
  bottom: boolean;
  /** 묶음 메뉴면 그 안의 화면들 */
  tabs: NavTab[] | null;
}

/** 하단 탭에 바로 보이는 최대 개수. 메뉴가 이보다 많으면 앞 4개 + 더보기 = 5칸 */
export const BOTTOM_TAB_LIMIT = 4;

/** 매장 사장님·매니저의 "오늘": PR 1에서는 출퇴근 화면의 오늘 탭 (요약 페이지는 PR 3d) */
export const STORE_TODAY_PATH = 'attendance?tab=today';
/** 매장 "출퇴근" 메뉴: 같은 화면의 오늘이 아닌 탭 */
export const STORE_ATTENDANCE_PATH = 'attendance?tab=pending';

const tab = (key: Section, label: string, current: Section, path: string = key): NavTab =>
  ({ key, label, path, current: key === current });

const link = (key: Section, label: string, current: Section, bottom: boolean, path: string = key): NavItem =>
  ({ key, label, path, current: key === current, bottom, tabs: null });

const group = (key: NavItem['key'], label: string, tabs: NavTab[], bottom: boolean): NavItem =>
  ({ key, label, path: tabs[0].path, current: tabs.some((t) => t.current), bottom, tabs });

/**
 * 역할별 메뉴 (설계 2.2 표). items: 메뉴 순서대로, tabs: 지금 화면이 묶음 메뉴 안이면 그 페이지 탭.
 * 매장의 current='today'는 출퇴근 화면의 오늘 탭을 뜻한다 (AttendancePage가 탭에 따라 넘긴다)
 */
export function storeNav(store: MyStore, current: Section): { items: NavItem[]; tabs: NavTab[] | null } {
  const items = menuOf(store, current);
  const inGroup = items.find((i) => i.tabs && i.current);
  return { items, tabs: inGroup?.tabs ?? null };
}

function menuOf(store: MyStore, current: Section): NavItem[] {
  const manageable = canManageStore(store.role, store.status);
  const owner = store.role === 'OWNER';
  const terms = termsFor(store.type);

  if (store.type === 'ACADEMY') {
    if (!manageable) {
      // 강사: 내 근무가 첫 화면, 담당 반 학생 조회 (4개라 더보기 없음)
      return [
        link('work', '내 근무', current, true),
        link('my-classes', '담당 반', current, true),
        link('coupons', '내 쿠폰', current, true),
        link('payroll', '내 명세서', current, true),
      ];
    }
    // 원장·실장: 학생 중심. 학생 쿠폰 사용 처리는 포인트·쿠폰, 강사 일은 "강사" 안 탭으로
    return [
      link('today', '오늘', current, true),
      link('students', '학생', current, true),
      link('classes', '반·시간표', current, true),
      link('points', '포인트·쿠폰', current, true),
      group('staff', terms.member, [
        tab('schedules', '근무표', current),
        tab('attendance', '출퇴근', current),
        tab('payroll', owner ? '급여' : '내 명세서', current),
        tab('coupons', `${terms.member} 쿠폰`, current),
        ...(owner ? [] : [tab('work', '내 근무', current)]),
      ], false),
      link('manage', '설정', current, false),
    ];
  }

  if (!manageable) {
    return [
      link('work', '내 근무', current, true),
      link('coupons', '내 쿠폰', current, true),
      link('payroll', '내 명세서', current, true),
    ];
  }
  if (owner) {
    // 사장님: 오늘·근무표·출퇴근·쿠폰은 하단 탭, 급여·설정은 더보기
    return [
      link('today', '오늘', current, true, STORE_TODAY_PATH),
      link('schedules', '근무표', current, true),
      link('attendance', '출퇴근', current, true, STORE_ATTENDANCE_PATH),
      link('payroll', '급여', current, false),
      link('coupons', '쿠폰', current, true),
      link('manage', '설정', current, false),
    ];
  }
  // 매니저: 내 근무·명세서를 한 메뉴로 묶어 6개 안으로 (설계 D9)
  return [
    link('today', '오늘', current, true, STORE_TODAY_PATH),
    link('schedules', '근무표', current, true),
    link('attendance', '출퇴근', current, true, STORE_ATTENDANCE_PATH),
    link('coupons', '쿠폰', current, true),
    group('mine', '내 근무·명세서', [tab('work', '내 근무', current), tab('payroll', '내 명세서', current)], false),
    link('manage', '설정', current, false),
  ];
}

/** 하단 탭: 앞 4개(bottom) + 나머지(더보기 시트). 메뉴가 4개 이하이면 더보기 없음 */
export function bottomNav(items: NavItem[]): { tabs: NavItem[]; more: NavItem[] } {
  if (items.length <= BOTTOM_TAB_LIMIT) return { tabs: items, more: [] };
  return { tabs: items.filter((i) => i.bottom).slice(0, BOTTOM_TAB_LIMIT), more: items.filter((i) => !i.bottom) };
}

/**
 * 들어갔을 때 첫 화면 (/stores/{id}/ 뒤 경로). 학원 원장·실장은 오늘 출석,
 * 매장 사장님·매니저는 출퇴근 오늘 탭, 나머지(직원·강사·승인 전)는 내 근무
 */
export function homePathOf(store: MyStore): string {
  if (!canManageStore(store.role, store.status)) return 'work';
  return store.type === 'ACADEMY' ? 'today' : STORE_TODAY_PATH;
}
