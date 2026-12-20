import type { StoreType } from '@/api/store';

// 랜딩 페이지(/, /store, /academy) 메뉴·시작 버튼·그림 목록

/** 랜딩 메뉴 항목: section이면 같은 페이지 섹션으로 스크롤, to면 다른 주소로 */
export interface LandingNavItem {
  label: string;
  section?: string;
  to?: string;
}

/** 업종별 랜딩(/store, /academy)의 섹션 메뉴 */
export const INDUSTRY_SECTIONS: LandingNavItem[] = [
  { label: '기능', section: 'features' },
  { label: '요금', section: 'pricing' },
  { label: 'FAQ', section: 'faq' },
];

/** 첫 화면(/)의 메뉴: 업종별 랜딩으로 */
export const CHOOSER_NAV: LandingNavItem[] = [
  { label: '알바 매장', to: '/store' },
  { label: '학원', to: '/academy' },
];

/** 업종별 랜딩 주소 */
export const LANDING_PATH: Record<StoreType, string> = { STORE: '/store', ACADEMY: '/academy' };

/** 예전 주소 /?for=academy·/?for=store → 업종별 랜딩. 그 밖의 값이면 null (첫 화면 그대로) */
export function landingRedirect(forParam: string | null): string | null {
  if (forParam === 'academy') return LANDING_PATH.ACADEMY;
  if (forParam === 'store') return LANDING_PATH.STORE;
  return null;
}

/** 시작 버튼: 로그인 상태면 내 일터(매장·학원 선택)로, 아니면 회원가입으로 */
export const startCta = (loggedIn: boolean) =>
  loggedIn ? { label: '내 일터로', to: '/stores' } : { label: '무료로 시작하기', to: '/signup' };

/** 섹션으로 스크롤. 움직임 줄이기 설정이면 바로 이동한다 (고정 헤더 높이는 섹션의 scroll-margin으로 비운다) */
export function scrollToSection(id: string) {
  const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  document.getElementById(id)?.scrollIntoView({ behavior: reduce ? 'auto' : 'smooth', block: 'start' });
  history.replaceState(null, '', `#${id}`);
}

const phone = (name: string) => ({ src: `/landing/${name}.svg`, width: 240, height: 480 });
const tablet = (name: string) => ({ src: `/landing/${name}.svg`, width: 520, height: 360 });
const scene = (name: string) => ({ src: `/landing/${name}.svg`, width: 480, height: 320 });

/**
 * 랜딩 그림 (public/landing, 직접 그린 SVG). 사람은 단순한 모양, 실존 캐릭터·브랜드 없음.
 * 목업 안 이름은 흔한 이름이나 "직원 A", 숫자는 실제 기능에서 나올 수 있는 값만 쓴다
 */
export const LANDING_ART = {
  counter: scene('scene-counter'),
  classroom: scene('scene-classroom'),
  kiosk: scene('scene-kiosk'),
  storeClockIn: phone('store-phone-clock-in'),
  storeCoupons: phone('store-phone-coupons'),
  storeToday: phone('store-phone-today'),
  storePayslip: phone('store-phone-payslip'),
  storeSchedule: tablet('store-tablet-schedule'),
  academyKiosk: tablet('academy-tablet-kiosk'),
  academyToday: tablet('academy-tablet-today'),
  academyTimetable: tablet('academy-tablet-timetable'),
  academyPoints: phone('academy-phone-points'),
  academyTeacher: phone('academy-phone-teacher'),
};
