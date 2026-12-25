import { apiRequest } from '@/api/client';

// 학원 전용 API (학생·동의·반·시간표·수강·휴원·학원 설정). 알바 매장에서는 404(E008)

/** KINDER_5~7: 유치부 5·6·7세 (학원 관례인 한국식 나이) */
export type Grade = 'KINDER_5' | 'KINDER_6' | 'KINDER_7'
  | 'E1' | 'E2' | 'E3' | 'E4' | 'E5' | 'E6' | 'M1' | 'M2' | 'M3' | 'H1' | 'H2' | 'H3' | 'ETC';
export type StudentStatus = 'PENDING_CONSENT' | 'ACTIVE' | 'LEFT' | 'CONSENT_WITHDRAWN';

export interface ClassRef {
  classId: number;
  name: string;
}

/** 소속 반: 수업 반과 별개인 학원 안의 묶음 (초등부·중등부 등) */
export interface GroupRef {
  groupId: number;
  name: string;
}

export interface StudentGroup {
  groupId: number;
  name: string;
  sortOrder: number;
  /** 이 반에 속한 학생 수 (닫기 확인에 쓴다) */
  studentCount: number;
}

/** 원장·실장만 받는 학생 정보 (생년월일·만 나이 포함) */
export interface Student {
  studentId: number;
  name: string;
  grade: Grade;
  /** 선택. "YYYY-MM-DD" */
  birthDate: string | null;
  /** 오늘(서버 Asia/Seoul) 기준 만 나이 */
  age: number | null;
  group: GroupRef | null;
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
  /** 가장 최근 동의가 생년월일을 수집 항목에 넣은 문안(v2 이상)인가. 아니면 생년월일을 입력할 수 없다 */
  birthDateConsented: boolean;
  /** 동의 철회 뒤 파기 전에 서면 동의를 다시 기록해 되살렸을 때만 새 PIN 원문 (이 응답에서만 한 번). 그 밖에는 null */
  pin?: string | null;
}

/** 등록·재발급 직후에만 받는 PIN 원문. 서버는 원문을 저장하지 않아 다시 볼 수 없다 */
export interface StudentPin {
  student: Student;
  pin: string;
}

/** 학생 정보 수정. birthDate·groupId는 null이면 지운다 */
export interface StudentUpdateRequest {
  name: string;
  grade: Grade;
  birthDate: string | null;
  groupId: number | null;
}

export interface StudentRegisterRequest {
  name: string;
  grade: Grade;
  birthDate: string | null;
  groupId: number | null;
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
  /** 보호자 앱 철회 뒤 파기까지 기다리는 날 */
  graceDays: number;
}

/** 연간 달력: 날짜별 수업 회차 수 (회차 없는 날은 빠진다) */
export interface AcademyYearDay {
  date: string;
  sessionCount: number;
}

/** ACADEMY: 학원 전체 휴원, CLASS: 그 수업 휴강 */
export interface AcademyClosure {
  date: string;
  scope: 'ACADEMY' | 'CLASS';
  classId: number | null;
  className: string | null;
  reason: string | null;
}

export interface AcademyYearSummary {
  year: number;
  /** 학원을 만든 해. 연간 달력 ◀의 끝 */
  storeFirstYear: number;
  days: AcademyYearDay[];
  closures: AcademyClosure[];
}

const base = (storeId: number) => `/api/v1/stores/${storeId}`;
const studentPath = (storeId: number, studentId: number) => `${base(storeId)}/students/${studentId}`;
const classPath = (storeId: number, classId: number) => `${base(storeId)}/classes/${classId}`;

export function getStudents(storeId: number,
  filter: { status?: StudentStatus; classId?: number; groupId?: number; q?: string } = {}) {
  const params = new URLSearchParams();
  if (filter.status) params.set('status', filter.status);
  if (filter.classId) params.set('classId', String(filter.classId));
  if (filter.groupId) params.set('groupId', String(filter.groupId));
  if (filter.q?.trim()) params.set('q', filter.q.trim());
  const query = params.toString();
  return apiRequest<Student[]>(`${base(storeId)}/students${query ? `?${query}` : ''}`);
}

/** 보관 기간이 끝나 파기를 기다리는 학생 수 (목록·상세에서는 빠진다. 이름은 주지 않는다) */
export const getPurgePending = (storeId: number) =>
  apiRequest<{ count: number }>(`${base(storeId)}/students/purge-pending`);

export const registerStudent = (storeId: number, request: StudentRegisterRequest) =>
  apiRequest<StudentPin>(`${base(storeId)}/students`, { method: 'POST', body: request });

export const getStudent = (storeId: number, studentId: number) =>
  apiRequest<StudentDetail>(studentPath(storeId, studentId));

export const updateStudent = (storeId: number, studentId: number, body: StudentUpdateRequest) =>
  apiRequest<Student>(studentPath(storeId, studentId), { method: 'PATCH', body });

// 소속 반 (원장·실장)
const groupsPath = (storeId: number) => `${base(storeId)}/student-groups`;

export const getStudentGroups = (storeId: number) => apiRequest<StudentGroup[]>(groupsPath(storeId));

export const createStudentGroup = (storeId: number, name: string) =>
  apiRequest<StudentGroup>(groupsPath(storeId), { method: 'POST', body: { name } });

export const renameStudentGroup = (storeId: number, groupId: number, name: string) =>
  apiRequest<StudentGroup>(`${groupsPath(storeId)}/${groupId}`, { method: 'PATCH', body: { name } });

export const reorderStudentGroups = (storeId: number, groupIds: number[]) =>
  apiRequest<StudentGroup[]>(`${groupsPath(storeId)}/order`, { method: 'PUT', body: { groupIds } });

export const closeStudentGroup = (storeId: number, groupId: number) =>
  apiRequest<void>(`${groupsPath(storeId)}/${groupId}/close`, { method: 'POST' });

export const reissuePin = (storeId: number, studentId: number) =>
  apiRequest<StudentPin>(`${studentPath(storeId, studentId)}/pin`, { method: 'POST' });

export const leaveStudent = (storeId: number, studentId: number) =>
  apiRequest<Student>(`${studentPath(storeId, studentId)}/leave`, { method: 'POST' });

/** 새 동의서를 받아 동의를 다시 기록 (지금 문안 버전) */
export const recordConsent = (storeId: number, studentId: number,
  body: { received: boolean; guardianName: string; evidenceNote?: string }) =>
  apiRequest<StudentDetail>(`${studentPath(storeId, studentId)}/consents`, { method: 'POST', body });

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

/** 원장·실장: 전체 또는 teacherId 한 명. 강사는 본인 수업만 */
export const getAcademyYearSummary = (storeId: number, year: number, teacherId?: number | null) =>
  apiRequest<AcademyYearSummary>(`${base(storeId)}/academy/year-summary?year=${year}${teacherId ? `&teacherId=${teacherId}` : ''}`);

/** 역할과 관계없이 본인이 담당하는 수업만 (내 수업) */
export const getMyAcademyYearSummary = (storeId: number, year: number) =>
  apiRequest<AcademyYearSummary>(`${base(storeId)}/academy/year-summary/me?year=${year}`);

export const getAcademySettings = (storeId: number) => apiRequest<AcademySettings>(`${base(storeId)}/academy-settings`);

export const saveAcademySettings = (storeId: number, body: AcademySettingsInput) =>
  apiRequest<AcademySettings>(`${base(storeId)}/academy-settings`, { method: 'PUT', body });

export const getConsentForm = (storeId: number) => apiRequest<ConsentFormInfo>(`${base(storeId)}/academy-consent-form`);
