import { describe, expect, it } from 'vitest';
import { SignInPage } from '@/components/ui/sign-in';
import { inputTag, labelFor, markup } from '@/test/markup';

describe('로그인 칸 (이메일 또는 학생 계정 아이디)', () => {
  it('이메일 전용이 아닌 글자 칸이라 @ 없는 아이디도 넣을 수 있다', () => {
    const html = markup(<SignInPage />);

    expect(labelFor(html, 'email')).toBe('이메일 또는 아이디');
    expect(inputTag(html, 'email')).toContain('type="text"');
    expect(inputTag(html, 'email')).toMatch(/autocomplete="username"/i);
  });

  it('학생 계정 만들기(만 14세 이상) 링크가 있다', () => {
    const html = markup(<SignInPage />);

    expect(html).toContain('href="/student-signup"');
    expect(html).toContain('학생 계정 만들기 (만 14세 이상)');
  });
});

describe('로그인 화면 접근성', () => {
  it('"로그인 유지" 체크박스는 label이 연결돼 이름이 읽힌다 ("on"이 아니라)', () => {
    const html = markup(<SignInPage />);

    expect(labelFor(html, 'remember-me')).toBe('로그인 유지');
    expect(inputTag(html, 'remember-me')).toContain('type="checkbox"');
  });
});
