import { expect, test } from '@playwright/test';
import { createDailyClass, createStore, linkGuardian, registerStudent, unique, verifiedUser } from './support/api';
import { pageAs, seoulToday } from './support/pages';

// 보호자 출석 연락: 보호자가 자녀 화면에서 "결석해요"를 보내면 원장 오늘 출석 화면에 뜨고,
// 원장이 확인하면 보호자 알림에 "확인했어요"가 남는다 (사유 칸 없음)
test('보호자가 보낸 결석 연락을 원장이 확인하면 보호자 알림에 남는다', async ({ browser, request }) => {
  const owner = await verifiedUser(request, 'director');
  const guardian = await verifiedUser(request, 'parent');
  const storeId = await createStore(request, owner, 'ACADEMY', `E2E 학원 ${unique()}`);
  const classId = await createDailyClass(request, storeId, owner, '수학', seoulToday());
  const studentName = `학생${unique().slice(-4)}`;
  const { studentId } = await registerStudent(request, storeId, owner, studentName, [classId]);
  await linkGuardian(request, storeId, owner, guardian, studentId);

  // 보호자: 자녀 화면 → 결석해요 + 오늘 → 보내기
  const parentPage = await pageAs(browser, guardian);
  await parentPage.goto(`/guardian/children/${studentId}`);
  const notices = parentPage.getByTestId('child-notices');
  await notices.getByLabel('결석해요').check();
  await notices.getByLabel('날짜 (수업 있는 날)').fill(seoulToday());
  await notices.getByRole('button', { name: '연락 보내기' }).click();
  await expect(notices.getByText('연락을 보냈어요.', { exact: false })).toBeVisible();
  await expect(notices.getByTestId('child-notice')).toContainText('확인 전');

  // 원장: 오늘 출석 화면의 보호자 출석 연락 → 확인
  const ownerPage = await pageAs(browser, owner);
  await ownerPage.goto(`/stores/${storeId}/today`);
  const row = ownerPage.getByTestId('attendance-notice').filter({ hasText: studentName });
  await expect(row).toContainText('결석 연락');
  await row.getByRole('button', { name: /연락 확인$/ }).click();
  await ownerPage.getByRole('alertdialog').getByRole('button', { name: '확인' }).click();
  await expect(row).toContainText('확인됨');

  // 보호자: 알림에 처리 결과
  await parentPage.goto('/guardian/feed');
  await expect(parentPage.getByText(`${studentName}`, { exact: false }).filter({ hasText: '연락을 학원이 확인했어요' })).toBeVisible();
});
