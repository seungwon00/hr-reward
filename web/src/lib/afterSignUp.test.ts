import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '@/api/client';
import { afterSignUpPath } from '@/lib/afterSignUp';

const api = vi.hoisted(() => ({ login: vi.fn() }));
vi.mock('@/api/auth', () => ({ login: api.login }));

afterEach(() => vi.clearAllMocks());

describe('가입 직후 이동', () => {
  it('입력한 계정으로 로그인(로그인 유지 끔)하고 인증 화면으로, 돌아갈 경로는 이어 준다', async () => {
    api.login.mockResolvedValue(undefined);

    await expect(afterSignUpPath('a@test.com', 'pw123456!', '/stores/join?code=ABCD1234'))
      .resolves.toBe('/verify-email?next=%2Fstores%2Fjoin%3Fcode%3DABCD1234');
    expect(api.login).toHaveBeenCalledWith({ email: 'a@test.com', password: 'pw123456!' }, false);
  });

  it('돌아갈 경로가 없으면 인증 화면만', async () => {
    api.login.mockResolvedValue(undefined);

    await expect(afterSignUpPath('a@test.com', 'pw123456!', null)).resolves.toBe('/verify-email');
  });

  it('자동 로그인이 실패하면 로그인 화면으로 (돌아갈 경로 유지)', async () => {
    api.login.mockRejectedValue(new ApiError(429, 'C008', '요청이 너무 많습니다.'));

    await expect(afterSignUpPath('a@test.com', 'pw123456!', '/stores/new')).resolves.toBe('/login?next=%2Fstores%2Fnew');
  });
});
