import { apiRequest } from '@/api/client';

// 학원 전용 API (학생·동의·반·시간표·수강·휴원·학원 설정). 알바 매장에서는 404(E008)

export type Grade = 'E1' | 'E2' | 'E3' | 'E4' | 'E5' | 'E6' | 'M1' | 'M2' | 'M3' | 'H1' | 'H2' | 'H3' | 'ETC';
export type StudentStatus = 'PENDING_CONSENT' | 'ACTIVE' | 'LEFT' | 'CONSENT_WITHDRAWN';

export interface ClassRef {
  classId: number;
  name: string;
}

export interface Student {
  studentId: number;
  name: string;
  grade: Grade;
  status: StudentStatus;
  pinIssuedAt: string | null;
  leftAt: string | null;
  /** 이 날짜가 지나면 개인정보를 파기한다 (퇴원·동의 철회) */
  purgeAfter: string | null;
  /** 지금 수강 중인 반 */
  classes: ClassRef[];
}

export interface Consent {
  consentId: number;
  kind: 'GRANT' | 'WITHDRAW';
  method: 'PAPER' | 'APP';
  consentVersion: string;
  guardianName: string | null;
  recordedByName: string | null;
  evidenceNote: string | null;
  occurredAt: string;
}

export interface StudentDetail {
  student: Student;
  consents: Consent[];
}

/** 등록·재발급 직후에만 받는 PIN 원문. 서버는 원문을 저장하지 않아 다시 볼 수 없다 */
export interface StudentPin {
  student: Student;
  pin: string;
}

export interface StudentRegisterRequest {
  name: string;
  grade: Grade;
  classIds: number[];
  consent: { received: boolean; guardianName: string; evidenceNote?: string };
}

export interface ClassSchedule {
  scheduleId: number;
  /** 1 = 월요일 ... 7 = 일요일 */
  dayOfWeek: number;
  /** "HH:mm:ss" */
  startTime: string;
  endTime: string;
  validFrom: string;
  validTo: string | null;
}

export interface ClassStudent {
  studentId: number;
  name: string;
  grade: Grade;
  startDate: string;
}

export interface AcademyClass {
  classId: number;
  name: string;
  active: boolean;
  teacherMemberId: number | null;
  teacherName: string | null;
  /** 오늘 이후에도 유효한 시간표 (지금 것 + 예정된 것) */
  schedules: ClassSchedule[];
  students: ClassStudent[];
}

export interface ClassSlotInput {
  dayOfWeek: number;
  /** "HH:mm" */
  startTime: string;
  endTime: string;
}

export interface AcademyHoliday {
  holidayId: number;
  date: string;
  /** null이면 학원 전체 휴원 */
  classId: number | null;
  className: string | null;
  reason: string | null;
}

export interface AcademySettings {
  studentLateGraceMinutes: number;
  studentEarlyLeaveGraceMinutes: number;
  pinLength: 4 | 6;
  kioskShowPoints: boolean;
  retentionDaysAfterLeave: number;
  activeStudentCount: number;
  /** 활성 학생이 50명을 넘었는데 4자리 PIN이면 true */
  recommendSixDigitPin: boolean;
}

export type AcademySettingsInput = Omit<AcademySettings, 'activeStudentCount' | 'recommendSixDigitPin'>;

export interface ConsentFormInfo {
  academyName: string;
  consentVersion: string;
  retentionDaysAfterLeave: number;
}

const base = (storeId: number) => `/api/v1/stores/${storeId}`;
const studentPath = (storeId: number, studentId: number) => `${base(storeId)}/students/${studentId}`;
const classPath = (storeId: number, classId: number) => `${base(storeId)}/classes/${classId}`;

export function getStudents(storeId: number, filter: { status?: StudentStatus; classId?: number; q?: string } = {}) {
  const params = new URLSearchParams();
  if (filter.status) params.set('status', filter.status);
  if (filter.classId) params.set('classId', String(filter.classId));
  if (filter.q?.trim()) params.set('q', filter.q.trim());
  const query = params.toString();
  return apiRequest<Student[]>(`${base(storeId)}/students${query ? `?${query}` : ''}`);
}

export const registerStudent = (storeId: number, request: StudentRegisterRequest) =>
  apiRequest<StudentPin>(`${base(storeId)}/students`, { method: 'POST', body: request });

export const getStudent = (storeId: number, studentId: number) =>
  apiRequest<StudentDetail>(studentPath(storeId, studentId));

export const updateStudent = (storeId: number, studentId: number, body: { name: string; grade: Grade }) =>
  apiRequest<Student>(studentPath(storeId, studentId), { method: 'PATCH', body });

export const reissuePin = (storeId: number, studentId: number) =>
  apiRequest<StudentPin>(`${studentPath(storeId, studentId)}/pin`, { method: 'POST' });

export const leaveStudent = (storeId: number, studentId: number) =>
  apiRequest<Student>(`${studentPath(storeId, studentId)}/leave`, { method: 'POST' });

export const withdrawConsent = (storeId: number, studentId: number, body: { guardianName: string; evidenceNote?: string }) =>
  apiRequest<StudentDetail>(`${studentPath(storeId, studentId)}/consents/withdraw`, { method: 'POST', body });

export const getClasses = (storeId: number, includeInactive = false) =>
  apiRequest<AcademyClass[]>(`${base(storeId)}/classes?includeInactive=${includeInactive}`);

export const getMyClasses = (storeId: number) => apiRequest<AcademyClass[]>(`${base(storeId)}/classes/mine`);

export const createClass = (storeId: number, body: { name: string; teacherMemberId: number | null }) =>
  apiRequest<AcademyClass>(`${base(storeId)}/classes`, { method: 'POST', body });

export const updateClass = (storeId: number, classId: number, body: { name: string; teacherMemberId: number | null }) =>
  apiRequest<AcademyClass>(classPath(storeId, classId), { method: 'PUT', body });

export const deactivateClass = (storeId: number, classId: number) =>
  apiRequest<AcademyClass>(`${classPath(storeId, classId)}/deactivate`, { method: 'POST' });

export const activateClass = (storeId: number, classId: number) =>
  apiRequest<AcademyClass>(`${classPath(storeId, classId)}/activate`, { method: 'POST' });

export const replaceSchedules = (storeId: number, classId: number, effectiveFrom: string, slots: ClassSlotInput[]) =>
  apiRequest<AcademyClass>(`${classPath(storeId, classId)}/schedules`, { method: 'PUT', body: { effectiveFrom, slots } });

export const enrollStudent = (storeId: number, classId: number, studentId: number) =>
  apiRequest<AcademyClass>(`${classPath(storeId, classId)}/enrollments`, { method: 'POST', body: { studentId } });

export const unenrollStudent = (storeId: number, classId: number, studentId: number) =>
  apiRequest<AcademyClass>(`${classPath(storeId, classId)}/enrollments/${studentId}`, { method: 'DELETE' });

export const getHolidays = (storeId: number, from: string, to: string) =>
  apiRequest<AcademyHoliday[]>(`${base(storeId)}/academy-holidays?from=${from}&to=${to}`);

export const createHoliday = (storeId: number, body: { date: string; classId: number | null; reason?: string }) =>
  apiRequest<AcademyHoliday>(`${base(storeId)}/academy-holidays`, { method: 'POST', body });

export const deleteHoliday = (storeId: number, holidayId: number) =>
  apiRequest<void>(`${base(storeId)}/academy-holidays/${holidayId}`, { method: 'DELETE' });

export const getAcademySettings = (storeId: number) => apiRequest<AcademySettings>(`${base(storeId)}/academy-settings`);

export const saveAcademySettings = (storeId: number, body: AcademySettingsInput) =>
  apiRequest<AcademySettings>(`${base(storeId)}/academy-settings`, { method: 'PUT', body });

export const getConsentForm = (storeId: number) => apiRequest<ConsentFormInfo>(`${base(storeId)}/academy-consent-form`);
