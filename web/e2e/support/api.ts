import { expect, type APIRequestContext, type Page } from '@playwright/test';
import { CSRF_HEADER } from './env';
import { verificationCode } from './mailpit';

// 테스트 준비용 API 호출. 확인하려는 동작은 UI로 하고, 그 앞의 데이터(가입·인증·매장·학생 …)는 여기서 만든다.
// 테스트마다 새 계정·매장을 만들고 서로 공유하지 않는다

export const PASSWORD = 'E2e-pass1234!';

export interface User {
  email: string;
  name: string;
  token: string;
}

/** 테스트끼리 겹치지 않는 접미사 (병렬 worker 포함) */
export const unique = () => `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 7)}`;

export const randomPhone = () => `010${String(Math.floor(Math.random() * 1e8)).padStart(8, '0')}`;

async function ok<T>(response: Awaited<ReturnType<APIRequestContext['get']>>, what: string): Promise<T> {
  expect(response.ok(), `${what}: HTTP ${response.status()} ${await response.text()}`).toBeTruthy();
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

const auth = (token: string) => ({ Authorization: `Bearer ${token}` });

/** 필수·선택 약관 모두 동의한 목록 */
export async function agreedTerms(request: APIRequestContext) {
  const terms = await ok<{ type: string; version: string }[]>(await request.get('/api/v1/terms'), '약관 조회');
  return terms.map(({ type, version }) => ({ type, version }));
}

export async function login(request: APIRequestContext, email: string, password = PASSWORD): Promise<string> {
  const body = await ok<{ accessToken: string }>(await request.post('/api/v1/auth/login', {
    headers: CSRF_HEADER, data: { email, password },
  }), `로그인 ${email}`);
  return body.accessToken;
}

/** 가입 → 로그인 → 이메일 인증(Mailpit 코드)까지 마친 새 계정 */
export async function verifiedUser(request: APIRequestContext, label: string): Promise<User> {
  const email = `e2e-${label}-${unique()}@e2e.local`;
  const name = `${label}${unique().slice(-4)}`;
  await ok(await request.post('/api/v1/auth/signup', {
    data: { email, password: PASSWORD, name, phone: randomPhone(), agreedTerms: await agreedTerms(request) },
  }), `가입 ${email}`);
  const unverified = await login(request, email);
  const code = await verificationCode(email);
  await ok(await request.post('/api/v1/auth/email-verification/verify', { headers: auth(unverified), data: { code } }),
    `이메일 인증 ${email}`);
  // 인증 전에 받은 토큰에는 "인증됨" 권한이 없으므로 다시 로그인한다
  return { email, name, token: await login(request, email) };
}

/**
 * 브라우저 컨텍스트를 이 계정으로 로그인시킨다: page.request로 로그인 API를 불러 리프레시 쿠키를 그 컨텍스트에 심고
 * "세션 있음" 표시를 남기면, 앱은 다음 화면에서 재발급으로 로그인 상태가 된다 (로그인 화면 자체는 auth.e2e.ts에서만 UI로 확인)
 */
export async function signIn(page: Page, user: User) {
  await login(page.request, user.email);
  // 앱은 localStorage의 "세션 있음" 표시가 있을 때만 시작할 때 재발급을 시도한다 (api/tokenStore.ts)
  await page.goto('/');
  await page.evaluate(() => localStorage.setItem('hr-reward.hasSession', '1'));
}

export async function createStore(request: APIRequestContext, owner: User, type: 'STORE' | 'ACADEMY', name: string) {
  const body = await ok<{ storeId: number }>(await request.post('/api/v1/stores', {
    headers: auth(owner.token), data: { name, type },
  }), `${name} 만들기`);
  return body.storeId;
}

/** 초대 코드로 가입 신청 → 사장이 승인. 반환: memberId */
export async function joinAndApprove(request: APIRequestContext, storeId: number, owner: User, employee: User) {
  const { code } = await ok<{ code: string }>(await request.post(`/api/v1/stores/${storeId}/invitation`, {
    headers: auth(owner.token), data: {},
  }), '초대 코드');
  await ok(await request.post('/api/v1/stores/join', { headers: auth(employee.token), data: { code } }), '가입 신청');
  const members = await ok<{ memberId: number; name: string }[]>(
    await request.get(`/api/v1/stores/${storeId}/members`, { headers: auth(owner.token) }), '직원 목록');
  const memberId = members.find((m) => m.name === employee.name)!.memberId;
  await ok(await request.post(`/api/v1/stores/${storeId}/members/${memberId}/approve`, { headers: auth(owner.token) }),
    '가입 승인');
  return memberId;
}

/** 학생 등록(서면 동의 함께). classIds: 수강할 수업. 반환: studentId, PIN 원문 */
export async function registerStudent(request: APIRequestContext, storeId: number, owner: User, name: string,
                                      classIds: number[] = []) {
  const body = await ok<{ student: { studentId: number }; pin: string }>(await request.post(
    `/api/v1/stores/${storeId}/students`, {
      headers: auth(owner.token),
      data: { name, grade: 'E3', classIds, consent: { received: true, guardianName: '김보호' } },
    }), `학생 등록 ${name}`);
  return { studentId: body.student.studentId, pin: body.pin };
}

/** 태블릿 추가 → 1회용 연결 코드 */
export async function kioskPairingCode(request: APIRequestContext, storeId: number, owner: User) {
  const body = await ok<{ pairingCode: string }>(await request.post(`/api/v1/stores/${storeId}/kiosk-devices`, {
    headers: auth(owner.token), data: { name: '입구 태블릿' },
  }), '태블릿 추가');
  return body.pairingCode;
}

/** 오늘(서울)부터 월~일 매일 15:00~16:00 수업. 반환: classId */
export async function createDailyClass(request: APIRequestContext, storeId: number, owner: User, name: string,
                                       effectiveFrom: string) {
  const { classId } = await ok<{ classId: number }>(await request.post(`/api/v1/stores/${storeId}/classes`, {
    headers: auth(owner.token), data: { name },
  }), `수업 ${name}`);
  const slots = [1, 2, 3, 4, 5, 6, 7].map((dayOfWeek) => ({ dayOfWeek, startTime: '15:00', endTime: '16:00' }));
  await ok(await request.put(`/api/v1/stores/${storeId}/classes/${classId}/schedules`, {
    headers: auth(owner.token), data: { effectiveFrom, slots },
  }), `수업 시간표 ${name}`);
  return classId;
}

/** 포인트 규칙: 출석 threshold번마다 points점 (달마다 새로). 이름은 화면과 같이 내용 문구 */
export async function createPointRule(request: APIRequestContext, storeId: number, owner: User,
                                      { threshold, points }: { threshold: number; points: number }) {
  await ok(await request.post(`/api/v1/stores/${storeId}/student-reward-rules`, {
    headers: auth(owner.token),
    data: { name: `출석 ${threshold}번마다 +${points}점`, metric: 'ATTENDANCE_DAYS', threshold, period: 'MONTH', points },
  }), '포인트 규칙');
}

/** 교환 상품: 웹 폼과 같이 쿠폰 종류를 만든 뒤 그 종류로 상품을 만든다 */
export async function createExchangeItem(request: APIRequestContext, storeId: number, owner: User,
                                         { name, price, validDays = 30 }: { name: string; price: number; validDays?: number }) {
  const { templateId } = await ok<{ templateId: number }>(await request.post(`/api/v1/stores/${storeId}/coupon-templates`, {
    headers: auth(owner.token), data: { name, description: '', validDays },
  }), `교환 상품 쿠폰 ${name}`);
  await ok(await request.post(`/api/v1/stores/${storeId}/point-exchange-items`, {
    headers: auth(owner.token), data: { templateId, price },
  }), `교환 상품 ${name}`);
}

/** 원장 화면의 학생 포인트: 잔액과 출석 규칙별 이번 기간 횟수 */
export async function studentPoints(request: APIRequestContext, storeId: number, owner: User, studentName: string) {
  const balances = await ok<{ studentId: number; name: string }[]>(
    await request.get(`/api/v1/stores/${storeId}/student-points`, { headers: auth(owner.token) }), '학생 포인트 목록');
  const { studentId } = balances.find((s) => s.name === studentName)!;
  return ok<{ balance: number; progress: { threshold: number; count: number }[] }>(
    await request.get(`/api/v1/stores/${storeId}/students/${studentId}/points`, { headers: auth(owner.token) }),
    `학생 포인트 ${studentName}`);
}

/** 원장이 연결 코드를 발급하고 보호자가 그 코드로 자녀를 연결한다 (연결 화면 자체는 guardian-link.e2e.ts에서 UI로) */
export async function linkGuardian(request: APIRequestContext, storeId: number, owner: User, guardian: User,
                                   studentId: number) {
  const { code } = await ok<{ code: string }>(await request.post(
    `/api/v1/stores/${storeId}/students/${studentId}/link-codes`, { headers: auth(owner.token) }), '연결 코드 발급');
  await ok(await request.post('/api/v1/guardian/links', { headers: auth(guardian.token), data: { code } }), '자녀 연결');
}
