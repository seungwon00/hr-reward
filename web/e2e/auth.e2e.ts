import { expect, test } from '@playwright/test';
import { PASSWORD, randomPhone, unique } from './support/api';
import { verificationCode } from './support/mailpit';

// 가입 → 이메일 인증 → 로그아웃 → 로그인 (모두 UI). 인증 코드는 Mailpit에서 읽는다
test('가입하고 이메일 인증을 마치면 일터 목록으로 가고, 로그아웃 뒤 다시 로그인할 수 있다', async ({ page }) => {
  const email = `e2e-signup-${unique()}@e2e.local`;

  await page.goto('/signup');
  await page.locator('#name').fill('가입테스트');
  await page.locator('#email').fill(email);
  await page.locator('#phone').fill(randomPhone());
  await page.locator('#password').fill(PASSWORD);
  await page.locator('#passwordConfirm').fill(PASSWORD);
  await page.getByLabel('전체 동의').check();
  await page.getByRole('button', { name: '회원가입' }).click();

  // 가입하면 바로 로그인되어 인증 코드 화면으로
  await expect(page).toHaveURL(/\/verify-email/);
  await page.locator('#code').fill(await verificationCode(email));
  await page.getByRole('button', { name: '인증하기' }).click();

  await expect(page).toHaveURL(/\/stores/);
  await expect(page.getByText('아직 소속된 곳이 없어요')).toBeVisible();

  await page.getByRole('button', { name: '로그아웃' }).first().click();
  await expect(page).toHaveURL(/\/login|\/$/);

  await page.goto('/login');
  await page.locator('#email').fill(email);
  await page.locator('#password').fill(PASSWORD);
  await page.getByRole('button', { name: '로그인', exact: true }).click();
  await expect(page.getByText('아직 소속된 곳이 없어요')).toBeVisible();
});
