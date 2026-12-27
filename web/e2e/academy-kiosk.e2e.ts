import { expect, test } from '@playwright/test';
import {
  createDailyClass, createExchangeItem, createPointRule, createStore, kioskPairingCode, studentPoints, unique, verifiedUser,
} from './support/api';
import { pageAs, seoulToday } from './support/pages';

// 학원: 원장이 학생을 등록(서면 동의)하면 PIN이 한 번 보이고, 입구 태블릿에서 그 PIN으로 등원하면 오늘 출석 보드에 남는다.
// 태블릿은 사람 계정이 아니라 연결 코드로 받은 hr_kiosk 쿠키로 쓴다 (따로 된 브라우저 컨텍스트).
// 결과 화면의 다음 목표는 교환 상품 기준 ("간식 1개까지 20점 남았어요 (출석 약 6번)").
// 규칙은 브라우저 확인에서 환산이 틀렸던 조합: 3번마다 +10점, 10번마다 +100점 (둘 다 달마다 새로), 간식 1개 20점
test('원장이 등록한 학생이 태블릿에서 PIN으로 등원하면 오늘 출석 보드에 보인다', async ({ browser, request }) => {
  const owner = await verifiedUser(request, 'director');
  const storeId = await createStore(request, owner, 'ACADEMY', `E2E 학원 ${unique()}`);
  await createDailyClass(request, storeId, owner, '수학', seoulToday());
  await createPointRule(request, storeId, owner, { threshold: 3, points: 10 });
  await createPointRule(request, storeId, owner, { threshold: 10, points: 100 });
  await createExchangeItem(request, storeId, owner, { name: '간식 1개', price: 20 });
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
  // 다음 목표: 첫 출석은 3번째가 아니라 포인트가 없고, 간식 1개(20점)엔 3번째(+10)·6번째(+10) 출석이 필요하다.
  // 평균(출석 1번에 약 13점)으로 나누면 "약 2번"이 나와 틀렸다. 이번 출석이 횟수에 들어갔는지(그날 수업이 끝난 뒤 등원이면
  // 안 들어갈 수 있다)와 이번 달 남은 날(달마다 새로 규칙은 이번 달 안에서만 센다)은 실행 시각에 따라 달라 원장 API로 확인한다
  // 결과 화면은 몇 초 뒤 키패드로 돌아가므로 문구를 먼저 읽어 둔다
  const goal = await kiosk.getByTestId('kiosk-next-goal').innerText();
  const { balance, progress } = await studentPoints(request, storeId, owner, studentName);
  expect(balance).toBe(0);
  const count = progress.find((p) => p.threshold === 3)!.count;
  const needed = 6 - count;
  const [year, month, day] = seoulToday().split('-').map(Number);
  const monthDaysLeft = new Date(Date.UTC(year, month, 0)).getUTCDate() - day;
  const estimate = needed <= monthDaysLeft ? ` (출석 약 ${needed}번)` : '';
  expect(goal.replace(/\s+/g, ' ').trim()).toBe(`간식 1개까지 20점 남았어요${estimate}`);

  // 원장: 오늘 출석 보드에 등원 1
  await ownerPage.goto(`/stores/${storeId}/today`);
  const session = ownerPage.getByTestId('board-session').filter({ hasText: '수학' });
  await expect(session.getByTestId('board-summary')).toContainText('등원 1');
  await expect(session.getByText(studentName)).toBeVisible();
});
