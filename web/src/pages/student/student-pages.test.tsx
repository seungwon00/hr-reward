// @vitest-environment jsdom
import { Route, Routes, useLocation } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '@/api/client';
import type { ChildAttendance, ChildCoupon, ChildPoints } from '@/api/guardian';
import type { StudentAccountConsentForm, StudentMe } from '@/api/studentAccount';
import { loginNotice } from '@/lib/loginNotice';
import LoginPage from '@/pages/LoginPage';
import StudentSignUpPage from '@/pages/StudentSignUpPage';
import StudentHomePage from '@/pages/student/StudentHomePage';
import { button, cleanup, click, dialog, render, textOf, type, waitFor } from '@/test/dom';

// 학생 계정 웹 ②-a: 학생 화면(정보·출석·포인트·쿠폰, 본인 계정, 임시 비밀번호 안내, 볼 수 없음),
// 14세 이상 본인 가입(단계·에러별 되돌아가기), 로그인(학생 계정은 학생 화면으로). 오늘 = 2027-03-02

const api = vi.hoisted(() => ({
  getStudentMe: vi.fn(), getMyAttendance: vi.fn(), getMyPoints: vi.fn(), getMyCoupons: vi.fn(),
  changeMyPassword: vi.fn(), deleteMyAccount: vi.fn(), getSelfConsentForm: vi.fn(), signUpStudent: vi.fn(),
  login: vi.fn(), getMe: vi.fn(),
}));
vi.mock('@/api/studentAccount', async (o) => ({ ...(await o<typeof import('@/api/studentAccount')>()),
  getStudentMe: api.getStudentMe, getMyAttendance: api.getMyAttendance, getMyPoints: api.getMyPoints,
  getMyCoupons: api.getMyCoupons, changeMyPassword: api.changeMyPassword, deleteMyAccount: api.deleteMyAccount,
  getSelfConsentForm: api.getSelfConsentForm, signUpStudent: api.signUpStudent }));
vi.mock('@/api/auth', async (o) => ({ ...(await o<typeof import('@/api/auth')>()), login: api.login }));
vi.mock('@/api/user', async (o) => ({ ...(await o<typeof import('@/api/user')>()), getMe: api.getMe }));
vi.mock('@/lib/schedule', async (o) => ({ ...(await o<typeof import('@/lib/schedule')>()), seoulToday: () => '2027-03-02' }));

const student = (over: Partial<StudentMe> = {}): StudentMe => ({
  studentId: 7, name: '김민준', storeId: 3, academyName: '한빛학원', status: 'ACTIVE', pointBalance: 120,
  today: { checkInAt: '2027-03-02T14:55:00', checkOutAt: null, inAcademy: true }, origin: 'SELF', manageable: true, ...over,
});
const attendance: ChildAttendance = {
  studentId: 7, name: '김민준', month: '2027-03',
  sessions: [{ date: '2027-03-02', className: '수학', startTime: '15:00:00', endTime: '16:00:00', status: 'PRESENT', late: false,
    earlyLeave: false, missingCheckOut: false, checkInAt: '2027-03-02T14:55:00', checkOutAt: null }],
  visits: [], holidays: [],
};
const points: ChildPoints = { studentId: 7, name: '김민준', balance: 120, progress: [], nextItem: null, ledger: [] };
const coupons: ChildCoupon[] = [{
  couponId: 1, name: '간식 쿠폰', description: null, iconKey: null, code: 'K7QX2M9P', status: 'AVAILABLE',
  issuedAt: '2027-03-01T10:00:00', expiresAt: '2027-03-31T23:59:59', lastValidDate: '2027-03-31', daysLeft: 29, usedAt: null,
}];
const consentForm: StudentAccountConsentForm = {
  version: 'SA-S-1', title: '학생 계정 안내', items: ['로그인 아이디', '비밀번호(암호화)', '이름(학원 기록)'],
  purpose: '내 출석·포인트·쿠폰 보기', retention: '계정을 지우거나 학원 연결이 끝날 때까지', withdrawal: '계정 지우기 또는 학원에 요청',
};

function Where() {
  const location = useLocation();
  return <p data-testid="where">{location.pathname} {JSON.stringify(location.state ?? {})}</p>;
}
const where = async () => textOf(await waitFor(() => document.querySelector('[data-testid="where"]')));
const byTestId = (id: string) => document.querySelector<HTMLElement>(`[data-testid="${id}"]`);
const input = (id: string) => document.getElementById(id) as HTMLInputElement;
const submit = async (label: string) => {
  const form = document.querySelector<HTMLFormElement>(`form[aria-label="${label}"]`)!;
  await click(form.querySelector('button[type="submit"]')!);
};

beforeEach(() => {
  api.getStudentMe.mockResolvedValue(student());
  api.getMyAttendance.mockResolvedValue(attendance);
  api.getMyPoints.mockResolvedValue(points);
  api.getMyCoupons.mockResolvedValue(coupons);
  api.getSelfConsentForm.mockResolvedValue(consentForm);
  api.getMe.mockResolvedValue({ userId: 9, name: '김민준', accountType: 'CHILD', email: null, loginId: 'minjun01', emailVerified: false });
});
afterEach(() => {
  cleanup();
  sessionStorage.clear();
  vi.clearAllMocks();
});

describe('학생 화면', () => {
  const page = () => (
    <Routes>
      <Route path="/student" element={<StudentHomePage />} />
      <Route path="*" element={<Where />} />
    </Routes>
  );

  it('내 학원·이름·오늘, 출석 달력·포인트·쿠폰을 학생 API로 보여 준다', async () => {
    await render(page(), { path: '/student' });

    await waitFor(() => byTestId('child-points'));
    expect(textOf(document.body)).toContain('한빛학원');
    expect(textOf(document.querySelector('h1')!)).toBe('김민준');
    expect(textOf(byTestId('student-today')!)).toContain('14:55 등원');
    expect(textOf(byTestId('child-points')!)).toContain('120');
    expect(textOf(byTestId('child-coupon')!)).toContain('간식 쿠폰');
    expect(api.getMyAttendance).toHaveBeenCalledWith('2027-03');
    await waitFor(() => byTestId('child-session'));
  });

  it('직접 만든 계정(SELF)만 비밀번호 바꾸기·계정 지우기가 있다', async () => {
    await render(page(), { path: '/student' });
    const panel = await waitFor(() => byTestId('student-account'));

    expect(textOf(panel)).toContain('학생이 직접 만든 계정');
    expect(document.querySelector('form[aria-label="비밀번호 바꾸기"]')).not.toBeNull();
    expect(document.querySelector('form[aria-label="학생 계정 지우기"]')).not.toBeNull();
  });

  it('보호자가 만든 계정은 안내만 있고 버튼이 없다', async () => {
    api.getStudentMe.mockResolvedValue(student({ origin: 'GUARDIAN', manageable: false }));
    await render(page(), { path: '/student' });

    await waitFor(() => byTestId('guardian-managed'));
    expect(document.querySelector('form[aria-label="비밀번호 바꾸기"]')).toBeNull();
    expect(document.querySelector('form[aria-label="학생 계정 지우기"]')).toBeNull();
  });

  it('비밀번호를 바꾸면 로그인 화면으로 가서 새 비밀번호로 다시 로그인하라고 알린다', async () => {
    api.changeMyPassword.mockResolvedValue(undefined);
    await render(page(), { path: '/student' });
    await waitFor(() => byTestId('student-account'));

    await type(input('current-password'), 'Ab3Cd4Ef5Gh6');
    await type(input('new-password'), 'newPassword456!');
    await type(input('new-password-confirm'), 'newPassword456!');
    await submit('비밀번호 바꾸기');

    expect(api.changeMyPassword).toHaveBeenCalledWith('Ab3Cd4Ef5Gh6', 'newPassword456!');
    expect(await where()).toBe('/login {"studentPasswordChanged":true}');
  });

  it('새 비밀번호 확인이 다르면 보내지 않고, 지금 비밀번호가 틀리면(L008) 그 자리에서 알린다', async () => {
    await render(page(), { path: '/student' });
    await waitFor(() => byTestId('student-account'));

    await type(input('current-password'), 'wrong');
    await type(input('new-password'), 'newPassword456!');
    await type(input('new-password-confirm'), 'different456!');
    await submit('비밀번호 바꾸기');
    expect(textOf(document.querySelector('[role="alert"]')!)).toBe('새 비밀번호가 서로 달라요.');
    expect(api.changeMyPassword).not.toHaveBeenCalled();

    api.changeMyPassword.mockRejectedValue(new ApiError(400, 'L008', '현재 비밀번호가 올바르지 않습니다.'));
    await type(input('new-password-confirm'), 'newPassword456!');
    await submit('비밀번호 바꾸기');
    await waitFor(() => textOf(document.querySelector('[role="alert"]')!) === '지금 비밀번호가 맞지 않아요.');
    expect(byTestId('student-account')).not.toBeNull();
  });

  it('계정 지우기는 확인한 뒤에만 하고, 지우면 로그인 화면으로 간다', async () => {
    api.deleteMyAccount.mockResolvedValue(undefined);
    await render(page(), { path: '/student' });
    await waitFor(() => byTestId('student-account'));

    await type(input('delete-password'), 'password123!');
    await submit('학생 계정 지우기');
    expect(textOf(dialog()!)).toContain('되돌릴 수 없어요');
    await click(button('닫기', dialog()!)!);
    expect(api.deleteMyAccount).not.toHaveBeenCalled();

    await submit('학생 계정 지우기');
    await click(button('계정 지우기', dialog()!)!);
    expect(api.deleteMyAccount).toHaveBeenCalledWith('password123!');
    expect(await where()).toBe('/login {"studentAccountDeleted":true}');
  });

  it('임시 비밀번호로 로그인했을 수 있으면 바꾸라고 안내하고, 닫으면 다시 안 뜬다', async () => {
    sessionStorage.setItem('hr-reward:student-temporary-password-hint', '1');
    await render(page(), { path: '/student' });

    const hint = await waitFor(() => byTestId('temporary-password-hint'));
    expect(textOf(hint)).toContain('지금 비밀번호를 바꿔 주세요');
    expect(hint.querySelector('a')!.getAttribute('href')).toBe('#student-account');
    await click(button('닫기', hint)!);
    expect(byTestId('temporary-password-hint')).toBeNull();
    expect(sessionStorage.length).toBe(0);
  });

  it('보호자가 만든 계정에는 임시 비밀번호 안내가 없다 (원장 재설정은 직접 만든 계정만)', async () => {
    sessionStorage.setItem('hr-reward:student-temporary-password-hint', '1');
    api.getStudentMe.mockResolvedValue(student({ origin: 'GUARDIAN', manageable: false }));
    await render(page(), { path: '/student' });

    await waitFor(() => byTestId('guardian-managed'));
    expect(byTestId('temporary-password-hint')).toBeNull();
  });

  it('볼 수 없으면(404 E001) 이유를 알려 주고 출석·포인트를 부르지 않는다', async () => {
    api.getStudentMe.mockRejectedValue(new ApiError(404, 'E001', '학생을 찾을 수 없습니다.'));
    await render(page(), { path: '/student' });

    const message = await waitFor(() => byTestId('student-unavailable'));
    expect(textOf(message)).toContain('학원 연결이 끝났거나 보관 기간이 지났을 수 있어요');
    expect(api.getMyPoints).not.toHaveBeenCalled();
  });

  it('퇴원한 학생은 오늘 대신 지난 기록만 볼 수 있다고 알린다', async () => {
    api.getStudentMe.mockResolvedValue(student({ status: 'LEFT', today: null }));
    await render(page(), { path: '/student' });

    expect(textOf(await waitFor(() => byTestId('student-today')))).toBe('퇴원했어요. 지난 기록만 볼 수 있어요.');
  });
});

describe('학생 계정 만들기 (만 14세 이상 본인)', () => {
  const page = () => (
    <Routes>
      <Route path="/student-signup" element={<StudentSignUpPage />} />
      <Route path="*" element={<Where />} />
    </Routes>
  );

  const fillUntilConsent = async () => {
    await type(input('student-code'), 'ABCDE-23456');
    await submit('1. 학원에서 받은 코드');
    await type(input('student-login-id'), ' MinJun01 ');
    await type(input('student-password'), 'password123!');
    await type(input('student-password-confirm'), 'password123!');
    await submit('2. 아이디와 비밀번호');
    await waitFor(() => byTestId('student-consent-text'));
  };

  const checkbox = (text: string) =>
    [...document.querySelectorAll('label')].find((l) => textOf(l) === text)!.querySelector('input')!;

  it('코드 → 아이디·비밀번호 → 안내 본문·만 14세 확인·동의를 거쳐 만들고 로그인 화면으로 간다', async () => {
    api.signUpStudent.mockResolvedValue({ userId: 9, loginId: 'minjun01' });
    await render(page(), { path: '/student-signup' });
    await fillUntilConsent();

    expect(textOf(byTestId('student-consent-text')!)).toContain('로그인 아이디');
    expect(textOf(byTestId('student-consent-text')!)).toContain('계정을 지우거나 학원 연결이 끝날 때까지');
    const create = button('학생 계정 만들기')!;
    expect(create.disabled).toBe(true);
    await click(checkbox('만 14세 이상이에요.'));
    expect(create.disabled).toBe(true);
    await click(checkbox('위 안내를 읽고 동의해요.'));
    expect(create.disabled).toBe(false);
    await click(create);

    expect(api.signUpStudent).toHaveBeenCalledWith({
      code: 'ABCDE-23456', loginId: 'minjun01', password: 'password123!', selfAgeConfirmed: true, consentVersion: 'SA-S-1',
    });
    expect(await where()).toBe('/login {"studentSignedUp":"minjun01"}');
  });

  it('아이디 규칙·비밀번호 확인을 보내기 전에 본다 (대문자는 소문자로 만든다고 미리 보여 준다)', async () => {
    await render(page(), { path: '/student-signup' });
    await type(input('student-code'), 'ABCDE-23456');
    await submit('1. 학원에서 받은 코드');

    await type(input('student-login-id'), 'Kid_01');
    await type(input('student-password'), 'password123!');
    await type(input('student-password-confirm'), 'password123!');
    await submit('2. 아이디와 비밀번호');
    expect(textOf(document.querySelector('[role="alert"]')!)).toContain('영문 소문자·숫자 4~20자');

    await type(input('student-login-id'), 'MinJun01');
    expect(textOf(byTestId('login-id-preview')!)).toBe('minjun01(으)로 만들어요.');
    await type(input('student-password'), 'password123!');
    await type(input('student-password-confirm'), 'password124!');
    await submit('2. 아이디와 비밀번호');
    expect(textOf(document.querySelector('[role="alert"]')!)).toBe('비밀번호가 서로 달라요.');
    expect(byTestId('student-consent-text')).toBeNull();
  });

  it('코드가 틀리면(L001) 코드 단계로, 아이디가 겹치면(L003) 아이디 단계로 돌아간다', async () => {
    await render(page(), { path: '/student-signup' });
    await fillUntilConsent();
    await click(checkbox('만 14세 이상이에요.'));
    await click(checkbox('위 안내를 읽고 동의해요.'));

    api.signUpStudent.mockRejectedValueOnce(new ApiError(400, 'L001', '학생 연결 코드가 맞지 않거나 만료되었습니다.'));
    await click(button('학생 계정 만들기')!);
    await waitFor(() => document.querySelector('form[aria-label="1. 학원에서 받은 코드"]'));
    expect(textOf(document.querySelector('[role="alert"]')!)).toContain('코드를 다시 확인해 주세요');
    expect(input('student-code').value).toBe('ABCDE-23456');

    await submit('1. 학원에서 받은 코드');
    await submit('2. 아이디와 비밀번호');
    api.signUpStudent.mockRejectedValueOnce(new ApiError(409, 'L003', '이미 사용 중인 로그인 ID입니다.'));
    await click(button('학생 계정 만들기')!);
    await waitFor(() => document.querySelector('form[aria-label="2. 아이디와 비밀번호"]'));
    expect(textOf(document.querySelector('[role="alert"]')!)).toContain('이미 쓰고 있는 아이디');
  });

  it('안내가 바뀌었으면(L007) 새 안내를 다시 불러오고 동의를 다시 받는다', async () => {
    await render(page(), { path: '/student-signup' });
    await fillUntilConsent();
    await click(checkbox('만 14세 이상이에요.'));
    await click(checkbox('위 안내를 읽고 동의해요.'));

    api.signUpStudent.mockRejectedValueOnce(new ApiError(409, 'L007', '학생 계정 안내가 변경되었습니다.'));
    api.getSelfConsentForm.mockResolvedValueOnce({ ...consentForm, version: 'SA-S-2', purpose: '바뀐 목적' });
    await click(button('학생 계정 만들기')!);

    await waitFor(() => textOf(byTestId('student-consent-text') ?? document.body).includes('바뀐 목적'));
    expect(checkbox('위 안내를 읽고 동의해요.').checked).toBe(false);
    expect(button('학생 계정 만들기')!.disabled).toBe(true);
  });
});

describe('로그인 (이메일 또는 학생 계정 아이디)', () => {
  const page = () => (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="*" element={<Where />} />
    </Routes>
  );

  const signIn = async (identifier: string, password: string) => {
    await type(input('email'), identifier);
    await type(input('password'), password);
    await click(document.querySelector('form button[type="submit"]')!);
  };

  it('학생 계정은 가려던 주소(next)와 상관없이 학생 화면으로 간다', async () => {
    api.login.mockResolvedValue(undefined);
    await render(page(), { path: '/login?next=%2Fstores%2F3%2Fwork' });

    await signIn('minjun01', 'password123!');

    expect(api.login).toHaveBeenCalledWith({ email: 'minjun01', password: 'password123!' }, false);
    expect(await where()).toBe('/student {}');
    expect(sessionStorage.length).toBe(0);
  });

  it('임시 비밀번호 형식으로 로그인한 학생 계정은 안내 표시만 남긴다 (비밀번호는 남기지 않는다)', async () => {
    api.login.mockResolvedValue(undefined);
    await render(page(), { path: '/login' });

    await signIn('minjun01', 'Ab3Cd4Ef5Gh6');

    expect(await where()).toBe('/student {}');
    expect({ ...sessionStorage }).toEqual({ 'hr-reward:student-temporary-password-hint': '1' });
    expect(JSON.stringify({ ...sessionStorage, ...localStorage })).not.toContain('Ab3Cd4Ef5Gh6');
  });

  it('일반 계정은 예전처럼 가려던 주소로 간다', async () => {
    api.login.mockResolvedValue(undefined);
    api.getMe.mockResolvedValue({ userId: 1, name: '김사장', accountType: 'STANDARD', email: 'owner@test.com', loginId: null, emailVerified: true });
    await render(page(), { path: '/login?next=%2Fstores%2F3%2Fwork' });

    await signIn('owner@test.com', 'Ab3Cd4Ef5Gh6');

    expect(await where()).toBe('/stores/3/work {}');
    expect(sessionStorage.length).toBe(0);
  });

  it('틀리면(A001) 아이디·이메일 둘 다를 말하는 문구', async () => {
    api.login.mockRejectedValue(new ApiError(401, 'A001', '이메일 또는 비밀번호가 올바르지 않습니다.'));
    await render(page(), { path: '/login' });

    await signIn('minjun01', 'wrong');

    await waitFor(() => document.querySelector('[role="alert"]'));
    expect(textOf(document.querySelector('[role="alert"]')!)).toBe('아이디(이메일) 또는 비밀번호가 맞지 않아요.');
  });

  it('학생 가입·비밀번호 변경·계정 삭제 뒤 안내 문구', () => {
    expect(loginNotice({ studentSignedUp: 'minjun01' })).toContain('아이디 minjun01(으)로 로그인하세요');
    expect(loginNotice({ studentPasswordChanged: true })).toContain('새 비밀번호로 로그인해 주세요');
    expect(loginNotice({ studentAccountDeleted: true })).toContain('학생 계정을 지웠어요');
    expect(loginNotice(null)).toBeNull();
  });
});
