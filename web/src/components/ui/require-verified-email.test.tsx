// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest';
import { Route, Routes, useLocation } from 'react-router';
import { ApiError } from '@/api/client';
import type { Me } from '@/api/user';
import { RequireStudentAccount } from '@/components/ui/require-student-account';
import { RequireVerifiedEmail } from '@/components/ui/require-verified-email';
import { currentUserStore } from '@/lib/currentUser';
import { cleanup, render, waitFor } from '@/test/dom';

const api = vi.hoisted(() => ({ getMe: vi.fn() }));
vi.mock('@/api/user', () => ({ getMe: api.getMe }));

const ME: Me = { userId: 1, name: '김사장', accountType: 'STANDARD', email: 'owner@test.com', loginId: null, emailVerified: true };
const STUDENT: Me = { userId: 2, name: '김민준', accountType: 'CHILD', email: null, loginId: 'minjun01', emailVerified: false };

function VerifyPage() {
  const location = useLocation();
  return <p data-testid="verify">{location.pathname + location.search}</p>;
}

function Where() {
  const location = useLocation();
  return <p data-testid="where">{location.pathname}</p>;
}

function app() {
  return (
    <Routes>
      <Route path="/verify-email" element={<VerifyPage />} />
      <Route path="/stores/*" element={<RequireVerifiedEmail><p data-testid="page">화면</p></RequireVerifiedEmail>} />
      <Route path="/student" element={<RequireStudentAccount><p data-testid="student-page">학생 화면</p></RequireStudentAccount>} />
      <Route path="*" element={<Where />} />
    </Routes>
  );
}

const byTestId = (id: string) => document.querySelector(`[data-testid="${id}"]`);

afterEach(() => {
  cleanup();
  currentUserStore.clear();
  vi.clearAllMocks();
});

describe('이메일 인증 라우트 가드 (jsdom)', () => {
  it('인증된 사용자는 화면을 본다', async () => {
    api.getMe.mockResolvedValue(ME);
    await render(app(), { path: '/stores' });

    await waitFor(() => byTestId('page'));
    expect(byTestId('verify')).toBeNull();
  });

  it('인증 전이면 원래 주소를 next로 붙여 인증 화면으로 보낸다 (초대 코드 링크 유지)', async () => {
    api.getMe.mockResolvedValue({ ...ME, emailVerified: false });
    await render(app(), { path: '/stores/join?code=ABCD1234' });

    const verify = await waitFor(() => byTestId('verify'));
    expect(verify.textContent).toBe('/verify-email?next=%2Fstores%2Fjoin%3Fcode%3DABCD1234');
    expect(byTestId('page')).toBeNull();
  });

  it('사용자 정보를 불러오는 중에는 아무것도 그리지 않는다', async () => {
    api.getMe.mockReturnValue(new Promise(() => undefined));
    await render(app(), { path: '/stores' });

    expect(byTestId('page')).toBeNull();
    expect(byTestId('verify')).toBeNull();
  });

  it('불러오기가 실패하면 막지 않고 화면을 보여 준다', async () => {
    api.getMe.mockRejectedValue(new ApiError(503, 'C009', '일시적으로 확인할 수 없습니다.'));
    await render(app(), { path: '/stores' });

    await waitFor(() => byTestId('page'));
  });

  it('보고 있던 중에 미인증으로 갱신되면 인증 화면으로 보낸다 (API의 403 A008 이후)', async () => {
    api.getMe.mockResolvedValue(ME);
    await render(app(), { path: '/stores/1/work' });
    await waitFor(() => byTestId('page'));

    api.getMe.mockResolvedValue({ ...ME, emailVerified: false });
    await currentUserStore.refresh();

    const verify = await waitFor(() => byTestId('verify'));
    expect(verify.textContent).toBe('/verify-email?next=%2Fstores%2F1%2Fwork');
  });
});

describe('학생 계정 라우트 가드 (jsdom)', () => {
  it('학생 계정이 서비스 화면 주소로 오면 이메일 인증 화면이 아니라 학생 화면으로 보낸다', async () => {
    api.getMe.mockResolvedValue(STUDENT);
    await render(app(), { path: '/stores/join?code=ABCD1234' });

    await waitFor(() => byTestId('student-page'));
    expect(byTestId('verify')).toBeNull();
    expect(byTestId('page')).toBeNull();
  });

  it('학생 화면은 학생 계정만 본다', async () => {
    api.getMe.mockResolvedValue(STUDENT);
    await render(app(), { path: '/student' });

    await waitFor(() => byTestId('student-page'));
  });

  it('일반 계정이 학생 화면 주소로 오면 내 일터로 보낸다', async () => {
    api.getMe.mockResolvedValue(ME);
    await render(app(), { path: '/student' });

    await waitFor(() => byTestId('page'));
    expect(byTestId('student-page')).toBeNull();
  });
});
