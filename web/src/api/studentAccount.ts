import { endLocalSession } from '@/api/auth';
import { apiRequest } from '@/api/client';
import type { StudentStatus } from '@/api/academy';
import type { ChildAttendance, ChildCoupon, ChildPoints, GuardianChild } from '@/api/guardian';

// 학생 계정: 학생 본인 화면(/me/student)과 14세 이상 본인 가입 (설계 academy.md 6.5·6.6)

/** 계정을 만든 쪽. GUARDIAN: 보호자가 만듦(보호자가 관리), SELF: 학생이 학원 코드로 직접 만듦 */
export type ChildOrigin = 'GUARDIAN' | 'SELF';

export interface StudentMe {
  studentId: number;
  name: string;
  storeId: number;
  academyName: string;
  status: StudentStatus;
  pointBalance: number;
  /** 수강 중일 때만. 퇴원했으면 null */
  today: GuardianChild['today'];
  origin: ChildOrigin;
  /** 본인이 비밀번호 변경·계정 삭제를 할 수 있나 (SELF만) */
  manageable: boolean;
}

/** 학생 계정 안내·동의 문안. 동의할 때 version을 그대로 보낸다 */
export interface StudentAccountConsentForm {
  version: string;
  title: string;
  items: string[];
  purpose: string;
  retention: string;
  withdrawal: string;
}

export interface StudentSignUpRequest {
  code: string;
  loginId: string;
  password: string;
  selfAgeConfirmed: boolean;
  consentVersion: string;
}

const ME = '/api/v1/me/student';

// 본문은 보호자의 자녀 정보와 같다 (같은 타입)
export const getStudentMe = () => apiRequest<StudentMe>(ME);
export const getMyAttendance = (month: string) => apiRequest<ChildAttendance>(`${ME}/attendance?month=${month}`);
export const getMyPoints = () => apiRequest<ChildPoints>(`${ME}/points`);
export const getMyCoupons = () => apiRequest<ChildCoupon[]>(`${ME}/coupons`);

// 비밀번호 변경·계정 삭제는 성공하면 서버가 모든 기기의 세션을 끝내고 리프레시 쿠키를 지운다.
// 이 브라우저의 로그인 상태(메모리 토큰·사용자 정보)도 바로 지운다 (다시 로그인)
export async function changeMyPassword(currentPassword: string, newPassword: string): Promise<void> {
  await apiRequest<void>(`${ME}/password`, { method: 'POST', body: { currentPassword, newPassword } });
  endLocalSession();
}

export async function deleteMyAccount(password: string): Promise<void> {
  await apiRequest<void>(`${ME}/account`, { method: 'DELETE', body: { password } });
  endLocalSession();
}

export const getSelfConsentForm = () =>
  apiRequest<StudentAccountConsentForm>('/api/v1/student-accounts/consent-form', { auth: false });

export const signUpStudent = (request: StudentSignUpRequest) =>
  apiRequest<{ userId: number; loginId: string }>('/api/v1/student-accounts', { method: 'POST', body: request, auth: false });
