import { describe, expect, it } from 'vitest';
import { afterLoginPath, loginPath, safeNextPath, signUpPath, verifyEmailPath } from '@/lib/nextPath';

describe('safeNextPath', () => {
  it.each([
    '/stores/3/work',
    '/stores',
    '/stores/3/attendance?month=2030-01',
    '/stores/3/coupons#mine',
  ])('앱 내부 경로 허용: %s', (path) => {
    expect(safeNextPath(path)).toBe(path);
  });

  it.each([
    ['//evil.com', '프로토콜 상대 주소'],
    ['/\\evil.com', '역슬래시는 브라우저가 / 로 읽는다'],
    ['/\\/evil.com', '역슬래시 + 슬래시'],
    ['/stores\\..\\evil', '역슬래시가 중간에 있어도'],
    ['https://evil.com', '절대 주소'],
    ['http:/evil.com', '스킴'],
    ['javascript:alert(1)', '스크립트 스킴'],
    ['evil.com', '/로 시작하지 않음'],
    ['/\t/evil.com', '탭은 브라우저가 지워서 //evil.com이 된다'],
    ['/\n/evil.com', '줄바꿈'],
    ['/stores\u0000', '널 문자'],
    ['/stores\u007f', 'DEL 문자'],
    ['/login', '로그인 화면으로 다시 돌아가면 의미 없음'],
    ['/login?next=/stores', '로그인 화면 (쿼리 포함)'],
    ['/signup', '회원가입 화면'],
    ['', '빈 값'],
  ])('거부: %j (%s)', (path) => {
    expect(safeNextPath(path)).toBeNull();
  });

  it('값이 없으면 null', () => {
    expect(safeNextPath(null)).toBeNull();
    expect(safeNextPath(undefined)).toBeNull();
  });
});

describe('로그인 경로', () => {
  it('로그인 후 이동: 안전하면 그 경로, 아니면 매장 선택', () => {
    expect(afterLoginPath('/stores/3/work')).toBe('/stores/3/work');
    expect(afterLoginPath('/\\evil.com')).toBe('/stores');
    expect(afterLoginPath(null)).toBe('/stores');
  });

  it('로그인·회원가입 주소에 돌아갈 경로를 인코딩해서 붙인다', () => {
    expect(loginPath('/stores/3/attendance?month=2030-01'))
      .toBe('/login?next=%2Fstores%2F3%2Fattendance%3Fmonth%3D2030-01');
    expect(signUpPath('/stores/3/work')).toBe('/signup?next=%2Fstores%2F3%2Fwork');
  });

  it('안전하지 않거나 없으면 ?next= 없이', () => {
    expect(loginPath('//evil.com')).toBe('/login');
    expect(loginPath(null)).toBe('/login');
    expect(signUpPath('https://evil.com')).toBe('/signup');
  });
});

describe('이메일 인증 경로', () => {
  it('인증 후 돌아갈 경로를 인코딩해서 붙인다', () => {
    expect(verifyEmailPath('/stores/new')).toBe('/verify-email?next=%2Fstores%2Fnew');
  });

  it('안전하지 않거나 없으면 ?next= 없이', () => {
    expect(verifyEmailPath('//evil.com')).toBe('/verify-email');
    expect(verifyEmailPath('https://evil.com')).toBe('/verify-email');
    expect(verifyEmailPath(null)).toBe('/verify-email');
  });
});
