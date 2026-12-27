import type { AttendanceNotice, AttendanceNoticeStatus, AttendanceNoticeType } from '@/api/attendanceNotice';
import { addDays, dayLabel } from '@/lib/schedule';

// 보호자 출석 연락 문구

/** 보호자가 고르는 말 그대로 */
export const NOTICE_TYPE_LABEL: Record<AttendanceNoticeType, string> = {
  ABSENT: '결석해요',
  LATE: '늦어요',
  EARLY_LEAVE: '일찍 가요',
};

/** 학원 화면의 짧은 이름 */
export const NOTICE_TYPE_SHORT: Record<AttendanceNoticeType, string> = {
  ABSENT: '결석',
  LATE: '지각',
  EARLY_LEAVE: '조퇴',
};

export const NOTICE_STATUS_LABEL: Record<AttendanceNoticeStatus, string> = {
  PENDING: '확인 전',
  CANCELLED: '취소함',
  CONFIRMED: '확인됨',
  REJECTED: '반려됨',
};

/** 보낼 수 있는 날짜: 오늘(서울) ~ 30일 뒤 (서버 AttendanceNotice.MAX_DAYS_AHEAD) */
export const NOTICE_MAX_DAYS_AHEAD = 30;
export const noticeDateRange = (today: string) => ({ min: today, max: addDays(today, NOTICE_MAX_DAYS_AHEAD) });

/**
 * 확인했을 때 무엇이 바뀌는지 (원장 확인 버튼 옆 안내): 결석만 사유 결석으로, 지각·조퇴는 판정 그대로
 */
export const confirmEffect = (type: AttendanceNoticeType) =>
  type === 'ABSENT' ? '그날 수업이 사유 결석으로 바뀌어요.' : '출석 판정은 그대로이고 "미리 연락함"으로 남아요.';

/** "3/9 (화) 결석해요" */
export const noticeSummary = (n: Pick<AttendanceNotice, 'type' | 'date'>) => `${dayLabel(n.date)} ${NOTICE_TYPE_LABEL[n.type]}`;

/** 보호자 피드 한 줄: "김민준 3/9 (화) 결석해요 연락을 학원이 확인했어요" */
export function noticeFeedText(studentName: string, notice: { type: AttendanceNoticeType; date: string; status: AttendanceNoticeStatus }) {
  const result = notice.status === 'CONFIRMED' ? '확인했어요' : '반려했어요';
  return `${studentName} ${noticeSummary(notice)} 연락을 학원이 ${result}`;
}
