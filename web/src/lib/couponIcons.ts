import {
  Apple, BookOpen, Candy, Clock, Coffee, Cookie, CreditCard, Croissant, CupSoda, Gamepad2, Gift, Heart, IceCreamCone,
  type LucideIcon, Medal, Milk, Music, NotebookPen, Palette, Pencil, Pizza, Puzzle, Sandwich, Star, Sticker, Ticket,
  Trophy, Utensils,
} from 'lucide-react';

// 쿠폰 종류·학생 보상 규칙 아이콘 (설계 ui-refresh 6.3). 키는 서버 CouponIcon enum과 같다.
// 모든 lucide 이름은 설치된 lucide-react 1.81.0에 있다(직접 그린 SVG 없음). 아이콘은 표시용이라 늘 이름 글자와 함께 쓴다

/** 칩 색: 랜딩 팔레트 연한 색 + 같은 계열 아이콘 색 (index.css --pal-*) */
const CHIP = {
  violet: 'bg-pal-violet-soft text-accent-strong',
  sky: 'bg-pal-sky-soft text-pal-sky',
  mint: 'bg-pal-mint-soft text-pal-mint',
  yellow: 'bg-pal-yellow-soft text-pal-yellow',
} as const;

export interface CouponIconDef {
  key: string;
  /** 화면 이름 (격자 칸 aria-label) */
  label: string;
  Icon: LucideIcon;
  /** 배경 칩 클래스 */
  chip: string;
}

const def = (key: string, label: string, Icon: LucideIcon, tone: keyof typeof CHIP): CouponIconDef =>
  ({ key, label, Icon, chip: CHIP[tone] });

/** 고를 수 있는 아이콘 26개 (격자 순서) */
export const COUPON_ICONS: readonly CouponIconDef[] = [
  def('SNACK', '간식', Cookie, 'yellow'),
  def('CANDY', '사탕·젤리', Candy, 'violet'),
  def('ICE_CREAM', '아이스크림', IceCreamCone, 'sky'),
  def('DRINK', '음료', CupSoda, 'sky'),
  def('COFFEE', '커피', Coffee, 'yellow'),
  def('MILK', '우유·주스', Milk, 'sky'),
  def('BREAD', '빵', Croissant, 'yellow'),
  def('SANDWICH', '샌드위치·김밥', Sandwich, 'mint'),
  def('PIZZA', '피자 파티', Pizza, 'yellow'),
  def('MEAL', '식사', Utensils, 'mint'),
  def('FRUIT', '과일', Apple, 'mint'),
  def('STATIONERY', '문구', Pencil, 'sky'),
  def('NOTEBOOK', '공책', NotebookPen, 'sky'),
  def('BOOK', '책', BookOpen, 'mint'),
  def('STICKER', '칭찬 스티커', Sticker, 'violet'),
  def('GAME_TIME', '게임 시간', Gamepad2, 'violet'),
  def('PUZZLE', '보드게임·퍼즐', Puzzle, 'mint'),
  def('MUSIC', '음악 시간', Music, 'violet'),
  def('ART', '그리기', Palette, 'yellow'),
  def('GIFT_CARD', '상품권', CreditCard, 'sky'),
  def('GIFT', '선물', Gift, 'violet'),
  def('TROPHY', '트로피', Trophy, 'yellow'),
  def('MEDAL', '메달', Medal, 'yellow'),
  def('STAR', '별·칭찬', Star, 'yellow'),
  def('TIME_OFF', '조기 퇴근·자유 시간', Clock, 'mint'),
  def('HEART', '마음', Heart, 'violet'),
];

/** 아이콘을 쓰는 곳: 쿠폰(쿠폰 종류·교환 상품·쿠폰)이면 기본 Ticket, 보상 규칙이면 기본 Star */
export type IconKind = 'coupon' | 'rule';

const DEFAULTS: Record<IconKind, CouponIconDef> = {
  coupon: { key: '', label: '쿠폰', Icon: Ticket, chip: CHIP.violet },
  rule: { key: '', label: '별', Icon: Star, chip: CHIP.yellow },
};

const BY_KEY = new Map(COUPON_ICONS.map((d) => [d.key, d]));

/** 고를 수 있는 키인지 (모르는 키는 기본 아이콘으로 보인다) */
export const isKnownIconKey = (key: string | null | undefined): key is string => !!key && BY_KEY.has(key);

/** 키 → 아이콘. null·빈 값·모르는 키(서버에만 새로 생긴 키 등)는 기본 아이콘 */
export const iconFor = (key: string | null | undefined, kind: IconKind = 'coupon'): CouponIconDef =>
  (isKnownIconKey(key) ? BY_KEY.get(key)! : DEFAULTS[kind]);

/** 기본 아이콘 선택지의 이름 */
export const defaultIconLabel = (kind: IconKind) => `기본 아이콘 (${DEFAULTS[kind].label})`;

/**
 * 수정 요청의 iconKey: 바뀌지 않았으면 보내지 않고(undefined, 서버가 그대로 둔다),
 * 지웠으면 ""(서버가 지운다), 바꿨으면 그 키
 */
export function iconKeyChange(before: string | null, after: string | null): string | undefined {
  if (before === after) return undefined;
  return after ?? '';
}
