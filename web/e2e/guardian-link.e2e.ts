import { expect, test } from '@playwright/test';
import { createStore, registerStudent, unique, verifiedUser } from './support/api';
import { pageAs } from './support/pages';

// 보호자: 원장이 학생 상세에서 연결 코드를 발급하면(한 번만 보임), 보호자가 그 코드로 자녀를 연결하고
// 원장 화면의 연결된 보호자 목록에 나타난다
test('원장이 발급한 연결 코드로 보호자가 자녀를 연결하면 양쪽 화면에 보인다', async ({ browser, request }) => {
  const owner = await verifiedUser(request, 'director');
  const guardian = await verifiedUser(request, 'parent');
  const academyName = `E2E 학원 ${unique()}`;
  const storeId = await createStore(request, owner, 'ACADEMY', academyName);
  const studentName = `학생${unique().slice(-4)}`;
  await registerStudent(request, storeId, owner, studentName);

  // 원장: 학생 상세 → 보호자 → 연결 코드 발급
  const ownerPage = await pageAs(browser, owner);
  await ownerPage.goto(`/stores/${storeId}/students`);
  await ownerPage.getByTestId('student-row').filter({ hasText: studentName }).click();
  const guardians = ownerPage.getByTestId('student-guardians');
  await guardians.getByRole('button', { name: '연결 코드 발급' }).click();
  const code = await ownerPage.getByTestId('link-code').innerText();
  expect(code.replace(/-/g, '')).toHaveLength(10);

  // 보호자: 코드 입력 → 자녀 화면, 자녀 목록에 학원 이름
  const parentPage = await pageAs(browser, guardian);
  await parentPage.goto('/guardian/link');
  await parentPage.getByLabel(/연결 코드/).fill(code);
  await parentPage.getByRole('button', { name: '연결하기' }).click();
  await expect(parentPage.getByText(`${studentName} 학생과 연결됐어요.`)).toBeVisible();
  await parentPage.goto('/guardian');
  await expect(parentPage.getByText(academyName)).toBeVisible();

  // 원장: 연결된 보호자 목록에 이 보호자
  await ownerPage.reload();
  await ownerPage.getByTestId('student-row').filter({ hasText: studentName }).click();
  await expect(ownerPage.getByTestId('guardian-row').filter({ hasText: guardian.name })).toBeVisible();
});
