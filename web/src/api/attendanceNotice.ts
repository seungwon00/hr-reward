import { apiRequest } from '@/api/client';

// 보호자 출석 연락 (보호자 → 학원, 설계 academy.md 5.3a). 종류 + 날짜만 (사유 칸 없음)

export type AttendanceNoticeType = 'ABSENT' | 'LATE' | 'EARLY_LEAVE';
export type AttendanceNoticeStatus = 'PENDING' | 'CANCELLED' | 'CONFIRMED' | 'REJECTED';

export interface AttendanceNotice {
  noticeId: number;
  studentId: number;
  studentName: string;
  type: AttendanceNoticeType;
  date: string;
  status: AttendanceNoticeStatus;
  sentAt: string;
  /** 취소·확인·반려한 시각 (처리 전이면 null) */
  closedAt: string | null;
}

// ---------------- 보호자 ----------------

const childNotices = (studentId: number) => `/api/v1/guardian/children/${studentId}/attendance-notices`;

export const getChildNotices = (studentId: number) => apiRequest<AttendanceNotice[]>(childNotices(studentId));

export const sendNotice = (studentId: number, type: AttendanceNoticeType, date: string) =>
  apiRequest<AttendanceNotice>(childNotices(studentId), { method: 'POST', body: { type, date } });

export const cancelNotice = (studentId: number, noticeId: number) =>
  apiRequest<AttendanceNotice>(`${childNotices(studentId)}/${noticeId}/cancel`, { method: 'POST' });

// ---------------- 원장·실장·강사 ----------------

const store = (storeId: number) => `/api/v1/stores/${storeId}`;

/** 그날 연락 (강사는 담당 수업 학생만) */
export const getNoticesOfDate = (storeId: number, date: string) =>
  apiRequest<AttendanceNotice[]>(`${store(storeId)}/attendance-notices?date=${date}`);

export const getNoticesOfStudent = (storeId: number, studentId: number) =>
  apiRequest<AttendanceNotice[]>(`${store(storeId)}/students/${studentId}/attendance-notices`);

export const confirmNotice = (storeId: number, noticeId: number) =>
  apiRequest<AttendanceNotice>(`${store(storeId)}/attendance-notices/${noticeId}/confirm`, { method: 'POST' });

export const rejectNotice = (storeId: number, noticeId: number) =>
  apiRequest<AttendanceNotice>(`${store(storeId)}/attendance-notices/${noticeId}/reject`, { method: 'POST' });
