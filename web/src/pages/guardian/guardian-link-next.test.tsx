// @vitest-environment jsdom
import { useLocation } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '@/App';
import { currentUserStore } from '@/lib/currentUser';
import { button, cleanup, click, render, type, waitFor } from '@/test/dom';

// 연결 안내문 주소(/guardian/link)로 처음 온 보호자: 로그인 화면 → 회원가입 → 자동 로그인 → 이메일 인증 →
// 다시 /guardian/link로 돌아온다 (?next가 끝까지 이어진다)

const state = vi.hoisted(() => ({ loggedIn: false, verified: false }));
const api = vi.hoisted(() => ({
  login: vi.fn(), signUp: vi.fn(), verifyEmail: vi.fn(), sendVerificationCode: vi.fn(), getMe: vi.fn(), getChildren: vi.fn(),
}));
vi.mock('@/api/auth', async (o) => ({
  ...(await o<typeof import('@/api/auth')>()),
  isLoggedIn: () => state.loggedIn, login: api.login, signUp: api.signUp, verifyEmail: api.verifyEmail,
  sendVerificationCode: api.sendVerificationCode,
}));
vi.mock('@/api/client', async (o) => ({ ...(await o<typeof import('@/api/client')>()), reissue: () => Promise.resolve() }));
vi.mock('@/api/user', () => ({ getMe: api.getMe }));
vi.mock('@/api/terms', async (o) => ({ ...(await o<typeof import('@/api/terms')>()), getTerms: () => Promise.resolve([
  { type: 'SERVICE', version: '2026-01', title: '이용약관', required: true, effectiveAt: '2026-01-01T00:00:00' },
]) }));
vi.mock('@/api/guardian', async (o) => ({ ...(await o<typeof import('@/api/guardian')>()), getChildren: api.getChildren }));

function Where() {
  const location = useLocation();
  return <p data-testid="where">{location.pathname + location.search}</p>;
}
const where = () => document.querySelector('[data-testid="where"]')!.textContent;
const input = (id: string) => document.getElementById(id) as HTMLInputElement;

afterEach(() => {
  cleanup();
  currentUserStore.clear();
  vi.clearAllMocks();
});

describe('연결 안내문 주소로 처음 온 보호자', () => {
  it('/guardian/link → 로그인 → 회원가입 → 자동 로그인 → 이메일 인증 → 다시 /guardian/link', async () => {
    api.login.mockImplementation(async () => {
      state.loggedIn = true;
    });
    api.signUp.mockResolvedValue({});
    api.verifyEmail.mockImplementation(async () => {
      state.verified = true;
    });
    api.getMe.mockImplementation(async () => ({ userId: 5, name: '김엄마', email: 'mom@test.com', emailVerified: state.verified }));
    api.getChildren.mockResolvedValue([]);
    await render(<><AppRoutes /><Where /></>, { path: '/guardian/link' });

    await waitFor(() => where() === '/login?next=%2Fguardian%2Flink');
    await click([...document.querySelectorAll('a')].find((a) => a.textContent === '회원가입')!);
    await waitFor(() => where() === '/signup?next=%2Fguardian%2Flink');

    await type(input('name'), '김엄마');
    await type(input('email'), 'mom@test.com');
    await type(input('phone'), '01012345678');
    await type(input('password'), 'Passw0rd!');
    await type(input('passwordConfirm'), 'Passw0rd!');
    await click(await waitFor(() => document.getElementById('terms-all')));
    await waitFor(() => button('회원가입') && !button('회원가입')!.disabled);
    await click(button('회원가입')!);

    await waitFor(() => where() === '/verify-email?next=%2Fguardian%2Flink');
    expect(api.login).toHaveBeenCalledWith({ email: 'mom@test.com', password: 'Passw0rd!' }, false);

    await waitFor(() => input('code'));
    await type(input('code'), '123456');
    await click(button('인증하기')!);

    await waitFor(() => where() === '/guardian/link');
    await waitFor(() => document.getElementById('link-code'));
    expect(api.verifyEmail).toHaveBeenCalledWith('123456');
  });
});
