import { describe, expect, it } from 'vitest';
import type { Me } from '@/api/user';
import { emailGate, studentGate } from '@/lib/emailGate';

const ME: Me = { userId: 1, name: '김사장', accountType: 'STANDARD', email: 'owner@test.com', loginId: null, emailVerified: true };
const STUDENT: Me = { userId: 2, name: '김민준', accountType: 'CHILD', email: null, loginId: 'minjun01', emailVerified: false };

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

  it('학생 계정은 이메일 인증과 상관없이 학생 화면으로', () => {
    expect(emailGate(STUDENT, false)).toBe('student');
    expect(emailGate({ ...STUDENT, emailVerified: true }, false)).toBe('student');
  });
});

describe('학생 화면 가드 판단', () => {
  it('학생 계정만 통과, 일반 계정은 다른 곳으로', () => {
    expect(studentGate(STUDENT, false)).toBe('pass');
    expect(studentGate(ME, false)).toBe('other');
    expect(studentGate({ ...ME, emailVerified: false }, false)).toBe('other');
  });

  it('불러오는 중이면 기다리고, 실패하면 막지 않는다', () => {
    expect(studentGate(null, false)).toBe('wait');
    expect(studentGate(null, true)).toBe('pass');
  });
});
