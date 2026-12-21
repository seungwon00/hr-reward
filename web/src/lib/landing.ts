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

/** 랜딩 섹션 배경: 흰색 사이사이에 화면 끝까지 꽉 찬 옅은 보라 / 하늘 / 민트 띠 (index.css --band-*) */
export type Tone = 'plain' | 'violet' | 'sky' | 'mint';

/**
 * 섹션 순서(i, 전체 count개)에 맞는 배경: 짝수 번째는 보라 → 하늘 → 민트를 돌아가며, 홀수 번째는 흰색.
 * 마지막 섹션은 늘 흰색: 바로 뒤가 진한 보라 시작하기 패널이라 색 패널이 붙지 않게 한다.
 * 그 때문에 마지막 두 섹션이 흰색으로 이어질 수 있지만(색 섹션 연속은 생기지 않는다) 앞쪽 배정은 그대로 둔다
 */
export const toneAt = (i: number, count: number): Tone =>
  (i % 2 === 1 || i === count - 1 ? 'plain' : (['violet', 'sky', 'mint'] as const)[(i / 2) % 3]);

/**
 * 띠 배경: 위·아래 --band-fade 길이만큼 흰색(--background) → 띠 색 세로 페이드, 가운데는 띠 색 단색.
 * 그라데이션 금지 규칙의 유일한 섹션 예외 (색은 흰색과 그 띠 색 두 개만). 흰 섹션은 배경 없음
 */
export function bandBackground(tone: Tone): string | undefined {
  if (tone === 'plain') return undefined;
  const band = `var(--band-${tone})`;
  return `linear-gradient(to bottom, var(--background), ${band} var(--band-fade), ${band} calc(100% - var(--band-fade)), var(--background))`;
}
