// 랜딩 페이지 메뉴와 시작 버튼

export const LANDING_SECTIONS = [
  { id: 'features', label: '기능' },
  { id: 'how-it-works', label: '이용 방법' },
  { id: 'pricing', label: '요금' },
  { id: 'faq', label: 'FAQ' },
] as const;

/** 시작 버튼: 로그인 상태면 내 일터(매장·학원 선택)로, 아니면 회원가입으로 */
export const startCta = (loggedIn: boolean) =>
  loggedIn ? { label: '내 일터로', to: '/stores' } : { label: '무료로 시작하기', to: '/signup' };

/** 섹션으로 스크롤. 움직임 줄이기 설정이면 바로 이동한다 (고정 헤더 높이는 섹션의 scroll-margin으로 비운다) */
export function scrollToSection(id: string) {
  const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  document.getElementById(id)?.scrollIntoView({ behavior: reduce ? 'auto' : 'smooth', block: 'start' });
  history.replaceState(null, '', `#${id}`);
}
