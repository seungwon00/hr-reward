import { describe, expect, it } from 'vitest';
import { landingRedirect, startCta } from '@/lib/landing';

describe('startCta', () => {
  it('비로그인이면 회원가입, 로그인 상태면 내 일터로', () => {
    expect(startCta(false)).toEqual({ label: '무료로 시작하기', to: '/signup' });
    expect(startCta(true)).toEqual({ label: '내 일터로', to: '/stores' });
  });
});

describe('landingRedirect: 예전 ?for= 주소', () => {
  it('academy → /academy, store → /store, 그 밖에는 그대로', () => {
    expect(landingRedirect('academy')).toBe('/academy');
    expect(landingRedirect('store')).toBe('/store');
    expect(landingRedirect(null)).toBeNull();
    expect(landingRedirect('etc')).toBeNull();
  });
});
