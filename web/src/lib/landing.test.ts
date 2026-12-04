import { describe, expect, it } from 'vitest';
import { startCta } from '@/lib/landing';

describe('startCta', () => {
  it('비로그인이면 회원가입, 로그인 상태면 내 매장으로', () => {
    expect(startCta(false)).toEqual({ label: '무료로 시작하기', to: '/signup' });
    expect(startCta(true)).toEqual({ label: '내 매장으로', to: '/stores' });
  });
});
