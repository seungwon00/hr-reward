import type { Consent, StudentDetail } from '@/api/academy';
import type { FeedItem, GuardianChild } from '@/api/guardian';
import type { MyStore } from '@/api/store';
import { newestConsentsFirst } from '@/lib/academy';
import { noticeFeedText } from '@/lib/attendanceNotice';
import { LEDGER_TYPE_LABEL, signedPoints } from '@/lib/studentPoints';
import { clockOf } from '@/lib/studentAttendance';

// 보호자 화면 공통 (원장 학생 상세의 "보호자" 섹션과 학부모 화면)

/** 학부모가 코드를 넣는 화면 */
export const GUARDIAN_LINK_PATH = '/guardian/link';

/** 인쇄 안내문에 적는 접속 주소 (지금 보고 있는 서비스 주소 + 코드 입력 화면) */
export const linkGuideUrl = (origin: string) => `${origin}${GUARDIAN_LINK_PATH}`;

/** "2027-03-05" → "3월 5일" */
export const monthDay = (date: string) => `${Number(date.slice(5, 7))}월 ${Number(date.slice(8, 10))}일`;

/** "2027-03-09T10:00:00" → "3월 9일 10:00" */
export const monthDayTime = (dateTime: string) => `${monthDay(dateTime)} ${dateTime.slice(11, 16)}`;

/** 읽기 쉽게 5자씩 끊는다 ("ABCDE-FGH23"). 입력할 때 하이픈은 서버가 무시한다 */
export const formatLinkCode = (code: string) => (code.length === 10 ? `${code.slice(0, 5)}-${code.slice(5)}` : code);

/** 앱 철회 배너: 가장 최근 동의 기록이 보호자 앱 철회이고 학생이 철회 상태일 때 (누가·파기 예정일) */
export function appWithdrawal(detail: StudentDetail): { guardianName: string; purgeAfter: string | null } | null {
  if (detail.student.status !== 'CONSENT_WITHDRAWN') return null;
  const latest: Consent | undefined = newestConsentsFirst(detail.consents)[0];
  if (!latest || latest.kind !== 'WITHDRAW' || latest.method !== 'APP') return null;
  return { guardianName: latest.guardianName ?? '보호자', purgeAfter: detail.student.purgeAfter };
}

/**
 * 철회 전 확인 문구 (1단계). graceDays는 동의서 응답값(앱 철회 뒤 파기까지 기다리는 날) —
 * 화면에 보이는 파기 예정일은 항상 서버 응답(purgeAfter)
 */
export const withdrawWarning = (graceDays: number) =>
  `철회하면 출석·포인트가 바로 멈추고, ${graceDays}일이 지난 뒤 기록이 모두 지워져요. `
  + '되돌리려면 학원에 서면 동의를 다시 해야 해요.';

/** 연결 코드를 너무 많이 틀렸을 때(429). Retry-After를 못 읽으면 시간 없이 */
export function linkRetryMessage(retryAfterSeconds: number | null): string {
  if (retryAfterSeconds === null) return '잠시 후 다시 시도해 주세요.';
  const wait = retryAfterSeconds < 60 ? `${Math.max(retryAfterSeconds, 1)}초` : `${Math.ceil(retryAfterSeconds / 60)}분`;
  return `잠시 후 다시 시도해 주세요. (${wait} 후)`;
}

/** 자녀 카드의 오늘 한 줄 */
export function todayLabel(today: GuardianChild['today']): string {
  if (!today || !today.checkInAt) return '오늘 아직 등원 전';
  if (today.inAcademy) return `${clockOf(today.checkInAt)} 등원 · 학원에 있어요`;
  if (today.checkOutAt) return `${clockOf(today.checkInAt)} 등원 · ${clockOf(today.checkOutAt)} 하원`;
  return `${clockOf(today.checkInAt)} 등원`;
}

/** 자녀 카드 상태: 철회 → 파기 예정일만, 퇴원 → 퇴원, 수강 중 → null */
export function childStatusLabel(child: GuardianChild): string | null {
  if (child.status === 'CONSENT_WITHDRAWN') {
    return child.purgeAfter ? `동의 철회됨 · ${monthDay(child.purgeAfter)} 파기 예정` : '동의 철회됨';
  }
  if (child.status === 'LEFT') return '퇴원';
  return null;
}

/** 자녀 상세를 열 수 있나 (철회한 자녀는 상세가 404) */
export const canOpenChild = (child: GuardianChild) => child.status === 'ACTIVE' || child.status === 'LEFT';

/** 하단 탭 "알림" 배지: 자녀별 안 읽음 합계 */
export const unreadTotal = (children: GuardianChild[]) => children.reduce((sum, c) => sum + c.unreadCount, 0);

/** 알림 탭 이름 (화면 읽기): "알림, 안 읽은 알림 3개" / 0이면 "알림" */
export const unreadTabLabel = (label: string, unread: number) => (unread > 0 ? `${label}, 안 읽은 알림 ${unread}개` : label);

/** 로그인 후 첫 화면: 소속된 곳이 없고 자녀가 있으면 보호자 홈으로 */
export const opensGuardianHome = (stores: MyStore[], children: GuardianChild[]) =>
  stores.length === 0 && children.length > 0;

/** 피드 한 줄 */
export function feedText(item: FeedItem): string {
  switch (item.type) {
    case 'CHECK_IN':
      return `${item.studentName} 등원`;
    case 'CHECK_OUT':
      return `${item.studentName} 하원`;
    case 'POINTS': {
      const label = item.ledgerType ? LEDGER_TYPE_LABEL[item.ledgerType] : '포인트';
      const amount = item.amount === null ? '' : ` ${signedPoints(item.amount)}점`;
      return `${item.studentName} ${label}${amount}${item.memo ? ` · ${item.memo}` : ''}`;
    }
    case 'CONSENT_WITHDRAWN':
      return `${item.studentName} 보호자 동의 철회 (${item.consentMethod === 'APP' ? '보호자 앱' : '학원에 서면으로'})`;
    case 'ATTENDANCE_NOTICE':
      return item.notice ? noticeFeedText(item.studentName, item.notice) : `${item.studentName} 출석 연락 처리`;
  }
}
