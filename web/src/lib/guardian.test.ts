import { describe, expect, it } from 'vitest';
import type { GuardianChild } from '@/api/guardian';
import {
  childStatusLabel, feedText, formatLinkCode, linkGuideUrl, linkRetryMessage, monthDay, opensGuardianHome, todayLabel, unreadTabLabel,
  unreadTotal, withdrawWarning,
} from '@/lib/guardian';

const child = (over: Partial<GuardianChild> = {}): GuardianChild => ({
  studentId: 7, name: '김민준', storeId: 3, academyName: '한빛학원', status: 'ACTIVE', purgeAfter: null, pointBalance: 0,
  today: null, unreadCount: 0, ...over,
});

describe('보호자 화면 문구', () => {
  it('코드는 5자씩 끊고, 안내문 주소는 지금 주소 + /guardian/link', () => {
    expect(formatLinkCode('ABCDEFGH23')).toBe('ABCDE-FGH23');
    expect(formatLinkCode('SHORT')).toBe('SHORT');
    expect(linkGuideUrl('https://hr.example.com')).toBe('https://hr.example.com/guardian/link');
    expect(monthDay('2027-03-05')).toBe('3월 5일');
  });

  it('오늘 한 줄: 등원 전 / 학원에 있음 / 하원', () => {
    expect(todayLabel(null)).toBe('오늘 아직 등원 전');
    expect(todayLabel({ checkInAt: '2027-03-02T14:55:00', checkOutAt: null, inAcademy: true })).toBe('14:55 등원 · 학원에 있어요');
    expect(todayLabel({ checkInAt: '2027-03-02T14:55:00', checkOutAt: '2027-03-02T16:05:00', inAcademy: false }))
      .toBe('14:55 등원 · 16:05 하원');
  });

  it('철회 확인 문구의 유예 일수는 동의서 응답값(graceDays)', () => {
    expect(withdrawWarning(3)).toContain('3일이 지난 뒤 기록이 모두 지워져요');
    expect(withdrawWarning(5)).toContain('5일이 지난 뒤');
  });

  it('철회한 자녀는 파기 예정일(서버 값), 퇴원은 "퇴원", 수강 중은 없음', () => {
    expect(childStatusLabel(child({ status: 'CONSENT_WITHDRAWN', purgeAfter: '2027-03-05' }))).toBe('동의 철회됨 · 3월 5일 파기 예정');
    expect(childStatusLabel(child({ status: 'LEFT' }))).toBe('퇴원');
    expect(childStatusLabel(child())).toBeNull();
  });

  it('429 안내: Retry-After가 있으면 분·초로', () => {
    expect(linkRetryMessage(null)).toBe('잠시 후 다시 시도해 주세요.');
    expect(linkRetryMessage(30)).toBe('잠시 후 다시 시도해 주세요. (30초 후)');
    expect(linkRetryMessage(1800)).toBe('잠시 후 다시 시도해 주세요. (30분 후)');
  });

  it('첫 화면: 소속 0곳 + 자녀 있음만 보호자 홈, 배지는 안 읽음 합계', () => {
    expect(opensGuardianHome([], [child()])).toBe(true);
    expect(opensGuardianHome([], [])).toBe(false);
    expect(unreadTotal([child({ unreadCount: 2 }), child({ unreadCount: 3 })])).toBe(5);
    expect(unreadTabLabel('알림', 3)).toBe('알림, 안 읽은 알림 3개');
    expect(unreadTabLabel('알림', 0)).toBe('알림');
  });

  it('피드 문구', () => {
    const base = { studentId: 7, studentName: '김민준', occurredAt: '2027-03-02T14:55:00', amount: null, ledgerType: null,
      memo: null, consentMethod: null, notice: null, unread: false } as const;
    expect(feedText({ ...base, type: 'CHECK_IN' })).toBe('김민준 등원');
    expect(feedText({ ...base, type: 'POINTS', amount: -50, ledgerType: 'ADJUST', memo: '분실' })).toBe('김민준 직접 차감 −50점 · 분실');
    expect(feedText({ ...base, type: 'CONSENT_WITHDRAWN', consentMethod: 'APP' })).toBe('김민준 보호자 동의 철회 (보호자 앱)');
    // 출석 연락 처리 결과
    expect(feedText({ ...base, type: 'ATTENDANCE_NOTICE', notice: { type: 'ABSENT', date: '2027-03-09', status: 'CONFIRMED' } }))
      .toBe('김민준 3/9 (화) 결석해요 연락을 학원이 확인했어요');
    expect(feedText({ ...base, type: 'ATTENDANCE_NOTICE', notice: { type: 'LATE', date: '2027-03-09', status: 'REJECTED' } }))
      .toBe('김민준 3/9 (화) 늦어요 연락을 학원이 반려했어요');
  });
});
