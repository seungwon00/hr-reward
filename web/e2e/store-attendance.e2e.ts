import { expect, test } from '@playwright/test';
import { createStore, joinAndApprove, unique, verifiedUser } from './support/api';
import { nextMonday, pageAs, seoulToday } from './support/pages';

// 매장: 사장이 근무표에 다음 주 근무를 넣으면 직원 달력에 보이고, 직원이 출근·퇴근하면 사장의 오늘 현황에 남는다.
// 출근은 지금 시각과 상관없는 "일정 외 근무"로 한다 (지각·조퇴·야간 판정은 백엔드 테스트가 맡는다)
test('사장이 넣은 근무가 직원에게 보이고, 직원의 출근·퇴근이 사장 화면에 남는다', async ({ browser, request }) => {
  const owner = await verifiedUser(request, 'owner');
  const employee = await verifiedUser(request, 'staff');
  const storeId = await createStore(request, owner, 'STORE', `E2E 카페 ${unique()}`);
  await joinAndApprove(request, storeId, owner, employee);

  // 사장: 다음 주 첫날에 직원 근무 추가 (기본 시간 그대로 저장)
  const ownerPage = await pageAs(browser, owner);
  await ownerPage.goto(`/stores/${storeId}/schedules`);
  await ownerPage.getByRole('button', { name: '다음 주' }).click();
  const name = employee.name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  await ownerPage.getByRole('button', { name: new RegExp(`^${name} .* 근무 추가$`) }).first().click();
  await ownerPage.getByRole('button', { name: '저장' }).click();
  await expect(ownerPage.getByRole('button', { name: new RegExp(`^${name} .* 수정$`) })).toBeVisible();

  // 직원: 내 근무 달력에 예정 근무 1건 (다음 주가 다음 달이면 달을 넘긴다)
  const staffPage = await pageAs(browser, employee);
  await staffPage.goto(`/stores/${storeId}/work`);
  if (nextMonday().slice(0, 7) !== seoulToday().slice(0, 7)) {
    await staffPage.getByRole('button', { name: '다음 달' }).click();
  }
  await expect(staffPage.getByLabel(/예정 근무 1건/)).toBeVisible();

  // 직원: 출근(일정 외 근무) → 퇴근
  await staffPage.getByRole('button', { name: /출근하기|일정 외 근무 시작/ }).click();
  await staffPage.getByRole('alertdialog').getByRole('button', { name: '출근하기' }).click();
  await expect(staffPage.getByTestId('today-status')).toContainText('근무 중');
  await staffPage.getByRole('button', { name: '퇴근하기' }).click();
  await staffPage.getByRole('alertdialog').getByRole('button', { name: '퇴근하기' }).click();
  await expect(staffPage.getByTestId('today-status')).toContainText('퇴근 완료');

  // 사장: 오늘 출근 현황의 "퇴근 완료" 1명이 이 직원
  await ownerPage.goto(`/stores/${storeId}/attendance`);
  await expect(ownerPage.getByRole('heading', { name: '퇴근 완료 1' })).toBeVisible();
  await expect(ownerPage.getByText(employee.name, { exact: true }).first()).toBeVisible();
});
