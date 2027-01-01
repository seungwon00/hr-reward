// @vitest-environment jsdom
import { afterEach, describe, expect, it } from 'vitest';
import { isValidLoginId, mayBeTemporaryPassword, normalizeLoginId, temporaryPasswordHint } from '@/lib/studentAccount';

describe('학생 계정 아이디 규칙 (서버 LoginId와 같게)', () => {
  it('앞뒤 공백을 빼고 소문자로 맞춘다', () => {
    expect(normalizeLoginId(' MinJun01 ')).toBe('minjun01');
  });

  it('소문자·숫자 4~20자만', () => {
    expect(isValidLoginId('minjun01')).toBe(true);
    expect(isValidLoginId(' MINJUN01 ')).toBe(true);
    expect(isValidLoginId('abcd')).toBe(true);
    expect(isValidLoginId('a'.repeat(20))).toBe(true);
    for (const bad of ['abc', 'a'.repeat(21), 'ki@d1', 'kid_01', '김민준1', 'kid 01']) {
      expect(isValidLoginId(bad)).toBe(false);
    }
  });
});

describe('임시 비밀번호로 로그인했을 수 있나', () => {
  it('아이디 로그인 + 헷갈리는 문자 뺀 54종 12자면 그렇다', () => {
    expect(mayBeTemporaryPassword('minjun01', 'Ab3Cd4Ef5Gh6')).toBe(true);
  });

  it('형식이 다르면 아니다: 특수문자·길이·헷갈리는 문자', () => {
    expect(mayBeTemporaryPassword('minjun01', 'password123!')).toBe(false);
    expect(mayBeTemporaryPassword('minjun01', 'Ab3Cd4Ef5Gh')).toBe(false);
    expect(mayBeTemporaryPassword('minjun01', 'Ab3Cd4Ef5Gh67')).toBe(false);
    for (const confusing of ['0', 'O', '1', 'I', 'L', 'i', 'l', 'o']) {
      expect(mayBeTemporaryPassword('minjun01', `Ab3Cd4Ef5Gh${confusing}`)).toBe(false);
    }
  });

  it('이메일 로그인(일반 계정)은 아니다', () => {
    expect(mayBeTemporaryPassword('owner@test.com', 'Ab3Cd4Ef5Gh6')).toBe(false);
  });
});

describe('임시 비밀번호 안내 표시', () => {
  afterEach(() => sessionStorage.clear());

  it('안내 여부만 세션 저장소에 두고 비밀번호는 남기지 않는다', () => {
    temporaryPasswordHint.set(true);
    expect(temporaryPasswordHint.get()).toBe(true);
    expect(Object.values({ ...sessionStorage })).toEqual(['1']);

    temporaryPasswordHint.set(false);
    expect(temporaryPasswordHint.get()).toBe(false);
    expect(sessionStorage.length).toBe(0);
  });
});
