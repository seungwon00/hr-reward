import type { Browser, Page } from '@playwright/test';
import { signIn, type User } from './api';

/** 한 사람 = 브라우저 컨텍스트 하나 (쿠키 분리). config의 use 옵션은 새 컨텍스트에 자동으로 붙지 않아 여기서 맞춘다 */
export async function pageAs(browser: Browser, user: User | null): Promise<Page> {
  const context = await browser.newContext({ baseURL: 'http://localhost:4173', locale: 'ko-KR', timezoneId: 'Asia/Seoul' });
  const page = await context.newPage();
  if (user) await signIn(page, user);
  return page;
}

/** 서울 기준 오늘 (YYYY-MM-DD) */
export const seoulToday = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Seoul' }).format(new Date());

/** 서울 기준 다음 주 월요일 (YYYY-MM-DD) */
export function nextMonday(): string {
  const today = new Date(`${seoulToday()}T00:00:00Z`);
  const daysToMonday = ((8 - today.getUTCDay()) % 7) || 7;
  today.setUTCDate(today.getUTCDate() + daysToMonday);
  return today.toISOString().slice(0, 10);
}
