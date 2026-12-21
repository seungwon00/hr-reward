import { Star, Ticket } from 'lucide-react';
import { describe, expect, it } from 'vitest';
import { COUPON_ICONS, iconFor, iconKeyChange, isKnownIconKey } from '@/lib/couponIcons';

// 서버 CouponIcon enum과 같은 26개 (ui-refresh 6.3)
const SERVER_KEYS = [
  'SNACK', 'CANDY', 'ICE_CREAM', 'DRINK', 'COFFEE', 'MILK', 'BREAD', 'SANDWICH', 'PIZZA', 'MEAL', 'FRUIT',
  'STATIONERY', 'NOTEBOOK', 'BOOK', 'STICKER', 'GAME_TIME', 'PUZZLE', 'MUSIC', 'ART',
  'GIFT_CARD', 'GIFT', 'TROPHY', 'MEDAL', 'STAR', 'TIME_OFF', 'HEART',
];

describe('쿠폰 아이콘 목록', () => {
  it('서버와 같은 26개 키, 이름·아이콘·칩 색이 모두 있다', () => {
    expect(COUPON_ICONS.map((d) => d.key)).toEqual(SERVER_KEYS);
    for (const d of COUPON_ICONS) {
      expect(d.label).not.toBe('');
      expect(d.Icon).toBeDefined();
      expect(d.chip).toMatch(/^bg-pal-\w+-soft text-/);
    }
    expect(new Set(COUPON_ICONS.map((d) => d.label)).size).toBe(26);
  });

  it('키가 없거나 모르는 키면 기본 아이콘: 쿠폰은 Ticket, 보상 규칙은 Star', () => {
    for (const key of [null, undefined, '', 'UNKNOWN_KEY', 'snack']) {
      expect(isKnownIconKey(key)).toBe(false);
      expect(iconFor(key).Icon).toBe(Ticket);
      expect(iconFor(key, 'rule').Icon).toBe(Star);
    }
    expect(iconFor('SNACK').label).toBe('간식');
    expect(iconFor('SNACK', 'rule').label).toBe('간식');
  });
});

describe('수정 요청의 iconKey', () => {
  it('그대로면 보내지 않고(undefined), 지우면 "", 바꾸면 그 키', () => {
    expect(iconKeyChange('COFFEE', 'COFFEE')).toBeUndefined();
    expect(iconKeyChange(null, null)).toBeUndefined();
    expect(iconKeyChange('COFFEE', null)).toBe('');
    expect(iconKeyChange(null, 'SNACK')).toBe('SNACK');
    expect(iconKeyChange('COFFEE', 'DRINK')).toBe('DRINK');
    // 모르는 키를 건드리지 않으면 그대로 둔다
    expect(iconKeyChange('UNKNOWN_KEY', 'UNKNOWN_KEY')).toBeUndefined();
  });
});
