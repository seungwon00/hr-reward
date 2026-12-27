import { apiRequest } from '@/api/client';
import type { StudentStatus } from '@/api/academy';
import type { CouponStatus } from '@/api/coupon';
import type { SessionStatus } from '@/api/studentAttendance';
import type { AttendanceNoticeStatus, AttendanceNoticeType } from '@/api/attendanceNotice';
import type { LedgerType, NextItem, RuleProgress } from '@/api/studentPoints';

// 보호자(학부모) 기능 (설계 academy.md 6.1·6.4, 서버 #84). 생년월일은 어떤 보호자 응답에도 없다

// ---------------- 원장·실장: 학생 상세 "보호자" ----------------

/** 발급한 연결 코드 원문. 이 응답에서만 한 번 받는다 (서버는 해시만 저장) */
export interface LinkCodeIssued {
  code: string;
  expiresAt: string;
}

export interface LinkedGuardian {
  linkId: number;
  name: string;
  email: string;
  linkedAt: string;
}

export interface StudentGuardians {
  guardians: LinkedGuardian[];
  /** 쓰지 않은 코드 (원문 없음). 없으면 null */
  activeCode: { createdAt: string; expiresAt: string; expired: boolean } | null;
}

/** 학생당 활성 보호자 연결 최대 수 (서버 GuardianLinkService.MAX_GUARDIANS) */
export const MAX_GUARDIANS = 4;

const studentPath = (storeId: number, studentId: number) => `/api/v1/stores/${storeId}/students/${studentId}`;

export const issueLinkCode = (storeId: number, studentId: number) =>
  apiRequest<LinkCodeIssued>(`${studentPath(storeId, studentId)}/link-codes`, { method: 'POST' });

export const revokeLinkCode = (storeId: number, studentId: number) =>
  apiRequest<void>(`${studentPath(storeId, studentId)}/link-codes/active`, { method: 'DELETE' });

export const getStudentGuardians = (storeId: number, studentId: number) =>
  apiRequest<StudentGuardians>(`${studentPath(storeId, studentId)}/guardians`);

export const removeGuardian = (storeId: number, studentId: number, linkId: number) =>
  apiRequest<void>(`${studentPath(storeId, studentId)}/guardians/${linkId}`, { method: 'DELETE' });

// ---------------- 학부모 ----------------

export interface GuardianChild {
  studentId: number;
  name: string;
  storeId: number;
  academyName: string;
  status: StudentStatus;
  /** 동의를 철회한 자녀의 파기 예정일. 그 밖에는 null */
  purgeAfter: string | null;
  /** 수강 중·퇴원 자녀의 포인트. 철회한 자녀는 null */
  pointBalance: number | null;
  /** 수강 중인 자녀의 오늘. 그 밖에는 null */
  today: { checkInAt: string | null; checkOutAt: string | null; inAcademy: boolean } | null;
  unreadCount: number;
}

export interface ChildSession {
  date: string;
  className: string;
  startTime: string;
  endTime: string;
  status: SessionStatus;
  late: boolean;
  earlyLeave: boolean;
  missingCheckOut: boolean;
  checkInAt: string | null;
  checkOutAt: string | null;
}

export interface ChildAttendance {
  studentId: number;
  name: string;
  month: string;
  sessions: ChildSession[];
  visits: { checkInAt: string; checkOutAt: string | null }[];
  holidays: { date: string; className: string | null; reason: string | null }[];
}

export interface ChildPoints {
  studentId: number;
  name: string;
  balance: number;
  progress: RuleProgress[];
  nextItem: NextItem | null;
  ledger: { amount: number; type: LedgerType; memo: string | null; reversed: boolean; createdAt: string }[];
}

export interface ChildCoupon {
  couponId: number;
  name: string;
  description: string | null;
  iconKey: string | null;
  code: string;
  status: CouponStatus;
  issuedAt: string;
  expiresAt: string;
  lastValidDate: string;
  daysLeft: number | null;
  usedAt: string | null;
}

/** 앱 동의 화면: 학원이 인쇄하는 동의서와 같은 문안을 그리는 값 + 내 앱 동의 */
export interface ChildConsentForm {
  studentId: number;
  studentName: string;
  academyName: string;
  consentVersion: string;
  retentionDaysAfterLeave: number;
  /** 앱 철회 뒤 파기까지 기다리는 날 (철회 확인 문구·동의서 문안) */
  graceDays: number;
  myConsent: { consentVersion: string; agreedAt: string; upToDate: boolean } | null;
}

export type FeedType = 'CHECK_IN' | 'CHECK_OUT' | 'POINTS' | 'CONSENT_WITHDRAWN' | 'ATTENDANCE_NOTICE';

export interface FeedItem {
  type: FeedType;
  studentId: number;
  studentName: string;
  occurredAt: string;
  amount: number | null;
  ledgerType: LedgerType | null;
  memo: string | null;
  consentMethod: 'PAPER' | 'APP' | null;
  /** 출석 연락 처리 결과일 때만 */
  notice: { type: AttendanceNoticeType; date: string; status: AttendanceNoticeStatus } | null;
  unread: boolean;
}

export interface GuardianFeed {
  items: FeedItem[];
  unreadCount: number;
  /** 다음 쪽 커서 (그대로 돌려보낸다). 더 없으면 null */
  nextCursor: string | null;
}

const GUARDIAN = '/api/v1/guardian';
const childPath = (studentId: number) => `${GUARDIAN}/children/${studentId}`;

export const linkChild = (code: string) =>
  apiRequest<GuardianChild>(`${GUARDIAN}/links`, { method: 'POST', body: { code } });

export const getChildren = () => apiRequest<GuardianChild[]>(`${GUARDIAN}/children`);

export const getChildAttendance = (studentId: number, month: string) =>
  apiRequest<ChildAttendance>(`${childPath(studentId)}/attendance?month=${month}`);

export const getChildPoints = (studentId: number) => apiRequest<ChildPoints>(`${childPath(studentId)}/points`);

export const getChildCoupons = (studentId: number) => apiRequest<ChildCoupon[]>(`${childPath(studentId)}/coupons`);

export const getChildConsentForm = (studentId: number) =>
  apiRequest<ChildConsentForm>(`${childPath(studentId)}/consent-form`);

export const grantChildConsent = (studentId: number, consentVersion: string) =>
  apiRequest<ChildConsentForm>(`${childPath(studentId)}/consents`, { method: 'POST', body: { consentVersion } });

export const withdrawChildConsent = (studentId: number) =>
  apiRequest<GuardianChild>(`${childPath(studentId)}/consents/withdraw`, { method: 'POST' });

export const unlinkChild = (studentId: number) => apiRequest<void>(childPath(studentId), { method: 'DELETE' });

export const getFeed = (cursor?: string | null) =>
  apiRequest<GuardianFeed>(`${GUARDIAN}/feed${cursor ? `?cursor=${encodeURIComponent(cursor)}` : ''}`);

export const markFeedSeen = () => apiRequest<void>(`${GUARDIAN}/feed/seen`, { method: 'POST' });
