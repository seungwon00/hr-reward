import { describe, expect, it } from 'vitest';
import type { Me } from '@/api/user';
import { EmailVerificationBanner, EmailVerificationRequired } from '@/components/ui/email-verification';
import { hrefs, markup, textOf } from '@/test/markup';

const ME: Me = { userId: 1, name: '김사장', email: 'owner@test.com', emailVerified: false };

describe('미인증 배너', () => {
  it('미인증이면 안내와 인증하기 버튼(/verify-email)을 보여 준다', () => {
    const html = markup(<EmailVerificationBanner me={ME} width="max-w-4xl" />);

    expect(textOf(html)).toContain('이메일 인증이 필요해요');
    expect(textOf(html)).toContain('인증하기');
    expect(hrefs(html)).toEqual(['/verify-email']);
  });

  it('인증됐거나 사용자 정보를 불러오기 전이면 그리지 않는다', () => {
    expect(markup(<EmailVerificationBanner me={{ ...ME, emailVerified: true }} width="max-w-4xl" />)).toBe('');
    expect(markup(<EmailVerificationBanner me={null} width="max-w-4xl" />)).toBe('');
  });
});

describe('매장 만들기 인증 안내', () => {
  it('인증을 마치면 매장 만들기로 돌아오도록 next를 붙인다', () => {
    const html = markup(<EmailVerificationRequired next="/stores/new" />);

    expect(textOf(html)).toContain('매장이나 학원을 만들려면 이메일 인증이 필요해요');
    expect(hrefs(html)).toEqual(['/verify-email?next=%2Fstores%2Fnew']);
  });
});
