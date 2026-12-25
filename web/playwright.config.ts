import { defineConfig, devices } from '@playwright/test';
import { E2E_API_PORT } from './e2e/support/env';

/**
 * E2E (Playwright). 한 줄 실행: 저장소 루트에서 `docker compose up -d` 뒤 `cd web && npm run e2e`.
 * - 백엔드는 개발 서버(8080)와 겹치지 않게 8081 + 별도 스키마 hr_reward_e2e로 띄운다 (e2e/start-backend.mjs)
 * - 웹은 빌드한 결과를 vite preview(4173)로 띄우고, preview 프록시가 /api를 8081로 넘긴다 (vite.config.ts)
 * - 테스트 데이터는 테스트마다 API로 새로 만든다 (계정·매장·학원을 공유하지 않는다)
 * - 시간에 기대는 판정(지각·야간·마감)은 백엔드 테스트가 맡고 여기서는 보지 않는다
 */
export default defineConfig({
  testDir: './e2e',
  testMatch: '**/*.e2e.ts', // vitest(*.test.ts·*.spec.ts)와 겹치지 않게
  fullyParallel: true,
  forbidOnly: !!process.env.CI,
  retries: 0, // 가끔만 실패하는 테스트를 재시도로 숨기지 않는다
  workers: process.env.CI ? 2 : undefined,
  reporter: process.env.CI ? [['list'], ['html', { open: 'never' }]] : [['list'], ['html', { open: 'on-failure' }]],
  globalSetup: './e2e/global-setup.ts',
  timeout: 60_000,
  expect: { timeout: 10_000 },
  use: {
    baseURL: 'http://localhost:4173',
    locale: 'ko-KR',
    timezoneId: 'Asia/Seoul',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    video: 'retain-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: [
    {
      command: 'node e2e/start-backend.mjs',
      url: `http://localhost:${E2E_API_PORT}/api/v1/terms`, // 공개 API로 기동 대기 (actuator 노출과 묶지 않는다)
      timeout: 300_000,
      reuseExistingServer: !process.env.CI,
      stdout: 'ignore',
      stderr: 'pipe',
    },
    {
      command: 'npm run build && npx vite preview --port 4173 --strictPort',
      url: 'http://localhost:4173',
      // 배포 빌드는 API 주소가 필요하다(api/client.ts). 같은 출처로 두고 preview 프록시가 8081로 넘긴다
      env: { VITE_API_BASE_URL: 'http://localhost:4173' },
      timeout: 180_000,
      reuseExistingServer: !process.env.CI,
    },
  ],
});
