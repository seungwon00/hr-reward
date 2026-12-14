import { describe, expect, it } from 'vitest';
import { SignInPage } from '@/components/ui/sign-in';
import { inputTag, labelFor, markup } from '@/test/markup';

describe('로그인 화면 접근성', () => {
  it('"로그인 유지" 체크박스는 label이 연결돼 이름이 읽힌다 ("on"이 아니라)', () => {
    const html = markup(<SignInPage />);

    expect(labelFor(html, 'remember-me')).toBe('로그인 유지');
    expect(inputTag(html, 'remember-me')).toContain('type="checkbox"');
  });
});
