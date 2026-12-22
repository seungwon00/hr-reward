import { describe, expect, it } from 'vitest';
import type { Me } from '@/api/user';
import { emailGate } from '@/lib/emailGate';

const ME: Me = { userId: 1, name: '김사장', email: 'owner@test.com', emailVerified: true };

describe('이메일 인증 가드 판단', () => {
  it('인증된 사용자는 통과', () => {
    expect(emailGate(ME, false)).toBe('pass');
  });

  it('인증 전이면 인증 화면으로', () => {
    expect(emailGate({ ...ME, emailVerified: false }, false)).toBe('verify');
  });

  it('불러오는 중이면 기다린다', () => {
    expect(emailGate(null, false)).toBe('wait');
  });

  it('불러오기가 실패하면 막지 않는다 (각 화면의 에러 처리에 맡김)', () => {
    expect(emailGate(null, true)).toBe('pass');
  });

  it('실패한 뒤에 정보를 받으면 받은 정보로 판단한다', () => {
    expect(emailGate({ ...ME, emailVerified: false }, true)).toBe('verify');
  });
});
