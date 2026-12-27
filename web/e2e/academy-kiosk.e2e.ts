import { expect, test } from '@playwright/test';
import {
  createDailyClass, createExchangeItem, createPointRule, createStore, kioskPairingCode, unique, verifiedUser,
} from './support/api';
import { pageAs, seoulToday } from './support/pages';

// 학원: 원장이 학생을 등록(서면 동의)하면 PIN이 한 번 보이고, 입구 태블릿에서 그 PIN으로 등원하면 오늘 출석 보드에 남는다.
// 태블릿은 사람 계정이 아니라 연결 코드로 받은 hr_kiosk 쿠키로 쓴다 (따로 된 브라우저 컨텍스트).
// 결과 화면의 다음 목표는 교환 상품 기준 ("간식 1개까지 20점 남았어요 (출석 약 2번)")
test('원장이 등록한 학생이 태블릿에서 PIN으로 등원하면 오늘 출석 보드에 보인다', async ({ browser, request }) => {
  const owner = await verifiedUser(request, 'director');
  const storeId = await createStore(request, owner, 'ACADEMY', `E2E 학원 ${unique()}`);
  await createDailyClass(request, storeId, owner, '수학', seoulToday());
  await createPointRule(request, storeId, owner, { threshold: 1, points: 10 });
  await createExchangeItem(request, storeId, owner, { name: '간식 1개', price: 30 });
  const studentName = `학생${unique().slice(-4)}`;

  // 원장: 학생 등록 → PIN 한 번 표시
  const ownerPage = await pageAs(browser, owner);
  await ownerPage.goto(`/stores/${storeId}/students`);
  // 목록이 비어 있으면 빈 화면에도 같은 버튼이 생긴다 (어느 쪽이든 같은 등록 폼): 머리의 버튼을 누른다
  await expect(ownerPage.getByTestId('empty-state')).toBeVisible();
  await ownerPage.getByRole('button', { name: '학생 등록' }).first().click();
  await ownerPage.getByLabel('학생 이름').fill(studentName);
  await ownerPage.getByLabel('수학').check();
  await ownerPage.getByLabel('동의한 보호자 이름').fill('김보호');
  await ownerPage.locator('#consent-received').check();
  await ownerPage.getByRole('button', { name: '등록하고 PIN 발급' }).click();
  const pin = (await ownerPage.getByTestId('pin').first().innerText()).replace(/\D/g, '');
  expect(pin).toMatch(/^\d{4,6}$/);

  // 태블릿: 연결 코드로 연결 → PIN 입력 → "맞아요" → 등원 완료
  const kiosk = await pageAs(browser, null);
  await kiosk.goto('/kiosk');
  await kiosk.getByLabel('연결 코드').fill(await kioskPairingCode(request, storeId, owner));
  await kiosk.getByRole('button', { name: '연결' }).click();
  await expect(kiosk.getByRole('heading', { name: '출석 번호를 눌러 주세요' })).toBeVisible();
  for (const digit of pin) await kiosk.getByRole('button', { name: digit, exact: true }).click();
  await kiosk.getByRole('button', { name: '확인' }).click();
  await expect(kiosk.getByText(studentName)).toBeVisible();
  await kiosk.getByRole('button', { name: '맞아요' }).click();
  await expect(kiosk.getByRole('img', { name: '등원 완료' })).toBeVisible();
  await expect(kiosk.getByTestId('kiosk-result')).toContainText(studentName);
  // 다음 목표는 교환 상품 기준: 간식 1개(30점)까지 남은 점수와 출석 환산(1번에 10점).
  // 등원 시각이 그날 수업이 끝난 뒤면 적립이 없을 수 있어(CI 시각에 따라) 보이는 잔액으로 기대 문구를 계산한다
  const balance = Number((await kiosk.getByText(/^내 포인트 \d+점$/).innerText()).replace(/\D/g, ''));
  const left = 30 - balance;
  await expect(kiosk.getByTestId('kiosk-next-goal')).toHaveText(`간식 1개까지 ${left}점 남았어요 (출석 약 ${left / 10}번)`);

  // 원장: 오늘 출석 보드에 등원 1
  await ownerPage.goto(`/stores/${storeId}/today`);
  const session = ownerPage.getByTestId('board-session').filter({ hasText: '수학' });
  await expect(session.getByTestId('board-summary')).toContainText('등원 1');
  await expect(session.getByText(studentName)).toBeVisible();
});
