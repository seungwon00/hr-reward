// @vitest-environment jsdom
import { Route, Routes, useLocation } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '@/api/client';
import type { ChildAttendance, ChildConsentForm, ChildCoupon, ChildPoints, FeedItem, GuardianChild } from '@/api/guardian';
import GuardianChildPage from '@/pages/guardian/GuardianChildPage';
import GuardianConsentPage from '@/pages/guardian/GuardianConsentPage';
import GuardianFeedPage from '@/pages/guardian/GuardianFeedPage';
import GuardianHomePage from '@/pages/guardian/GuardianHomePage';
import GuardianLinkPage from '@/pages/guardian/GuardianLinkPage';
import { button, cleanup, click, dialog, render, textOf, type, waitFor } from '@/test/dom';

// 보호자(학부모) 화면 (PR 6b): 자녀 목록(철회 표시), 코드 연결(성공·G001·429), 자녀 홈(출석·포인트·쿠폰),
// 알림(커서·안 읽음·읽음 처리), 동의 철회 2단계, 연결 해제. 오늘 = 2027-03-02

const api = vi.hoisted(() => ({
  getChildren: vi.fn(), linkChild: vi.fn(), getChildAttendance: vi.fn(), getChildPoints: vi.fn(), getChildCoupons: vi.fn(),
  getChildConsentForm: vi.fn(), grantChildConsent: vi.fn(), withdrawChildConsent: vi.fn(), unlinkChild: vi.fn(),
  getFeed: vi.fn(), markFeedSeen: vi.fn(),
}));
vi.mock('@/api/guardian', async (o) => ({ ...(await o<typeof import('@/api/guardian')>()), ...api }));
vi.mock('@/lib/schedule', async (o) => ({ ...(await o<typeof import('@/lib/schedule')>()), seoulToday: () => '2027-03-02' }));
vi.mock('@/lib/currentUser', async (o) => ({
  ...(await o<typeof import('@/lib/currentUser')>()),
  useCurrentUser: () => ({ userId: 5, name: '김엄마', email: 'mom@test.com', emailVerified: true }),
}));

const child = (over: Partial<GuardianChild> = {}): GuardianChild => ({
  studentId: 7, name: '김민준', storeId: 3, academyName: '한빛학원', status: 'ACTIVE', purgeAfter: null, pointBalance: 120,
  today: { checkInAt: '2027-03-02T14:55:00', checkOutAt: null, inAcademy: true }, unreadCount: 2, ...over,
});
const attendance: ChildAttendance = {
  studentId: 7, name: '김민준', month: '2027-03',
  sessions: [
    { date: '2027-03-02', className: '수학', startTime: '15:00:00', endTime: '16:00:00', status: 'PRESENT', late: false,
      earlyLeave: false, missingCheckOut: false, checkInAt: '2027-03-02T14:55:00', checkOutAt: '2027-03-02T16:05:00' },
    { date: '2027-03-01', className: '영어', startTime: '17:00:00', endTime: '18:00:00', status: 'ABSENT', late: false,
      earlyLeave: false, missingCheckOut: false, checkInAt: null, checkOutAt: null },
  ],
  visits: [{ checkInAt: '2027-03-02T14:55:00', checkOutAt: '2027-03-02T16:05:00' }],
  holidays: [],
};
const points: ChildPoints = {
  studentId: 7, name: '김민준', balance: 120,
  progress: [{ ruleId: 1, name: '출석 10번', iconKey: null, threshold: 10, period: 'MONTH', points: 100, count: 7, remaining: 3 }],
  nextItem: { itemName: '간식 1개', iconKey: 'SNACK', price: 130, pointsLeft: 10, attendancesLeft: 1 },
  ledger: [{ amount: 20, type: 'EARN_RULE', memo: '출석 1번', reversed: false, createdAt: '2027-03-02T14:55:00' }],
};
const coupons: ChildCoupon[] = [{
  couponId: 1, name: '간식 쿠폰', description: null, iconKey: null, code: 'K7QX2M9P', status: 'AVAILABLE',
  issuedAt: '2027-03-01T10:00:00', expiresAt: '2027-03-31T23:59:59', lastValidDate: '2027-03-31', daysLeft: 29, usedAt: null,
}];
const consentForm: ChildConsentForm = {
  studentId: 7, studentName: '김민준', academyName: '한빛학원', consentVersion: '2026-12-v3', retentionDaysAfterLeave: 365, graceDays: 3,
  myConsent: null,
};
const feedItem = (i: number, unread = false): FeedItem => ({
  type: 'POINTS', studentId: 7, studentName: '김민준', occurredAt: `2027-03-02T1${i % 10}:00:00`, amount: 1,
  ledgerType: 'EARN_MANUAL', memo: `칭찬 ${i}`, consentMethod: null, notice: null, unread,
});

function Where() {
  const location = useLocation();
  return <p data-testid="where">{location.pathname} {(location.state as { notice?: string } | null)?.notice ?? ''}</p>;
}
const where = async () => textOf(await waitFor(() => document.querySelector('[data-testid="where"]')));

beforeEach(() => {
  api.getChildren.mockResolvedValue([child()]);
  api.getChildAttendance.mockResolvedValue(attendance);
  api.getChildPoints.mockResolvedValue(points);
  api.getChildCoupons.mockResolvedValue(coupons);
  api.getChildConsentForm.mockResolvedValue(consentForm);
  api.markFeedSeen.mockResolvedValue(undefined);
  api.unlinkChild.mockResolvedValue(undefined);
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

describe('자녀 목록', () => {
  it('이름·학원·오늘·포인트, 알림 배지는 자녀별 안 읽음 합계', async () => {
    api.getChildren.mockResolvedValue([child(), child({ studentId: 8, name: '김서연', today: null, unreadCount: 1, pointBalance: 0 })]);
    await render(<GuardianHomePage />);

    const cards = await waitFor(() => {
      const found = document.querySelectorAll<HTMLElement>('[data-testid="child-card"]');
      return found.length === 2 ? [...found] : null;
    });
    expect(textOf(cards[0])).toContain('한빛학원');
    expect(textOf(cards[0])).toContain('14:55 등원 · 학원에 있어요');
    expect(textOf(cards[0])).toContain('포인트 120점');
    expect(cards[0].getAttribute('href')).toBe('/guardian/children/7');
    expect(textOf(cards[1])).toContain('오늘 아직 등원 전');
    expect(textOf(document.querySelector('[data-testid="unread-badge"]')!)).toBe('3');
    // 화면 읽기: 탭 이름에 안 읽은 수, 숫자 배지는 숨김 (위쪽 탭·하단 탭 둘 다)
    for (const nav of ['보호자 메뉴', '보호자 하단 메뉴']) {
      const feedTab = document.querySelector(`nav[aria-label="${nav}"] a[href="/guardian/feed"]`)!;
      expect(feedTab.getAttribute('aria-label')).toBe('알림, 안 읽은 알림 3개');
      expect(feedTab.querySelector('[data-testid="unread-badge"]')!.getAttribute('aria-hidden')).toBe('true');
      expect(document.querySelector(`nav[aria-label="${nav}"] a[href="/guardian"]`)!.getAttribute('aria-label')).toBe('자녀');
    }
  });

  it('동의를 철회한 자녀는 "동의 철회됨 · 파기 예정"만, 상세 링크가 없다', async () => {
    api.getChildren.mockResolvedValue([child({ status: 'CONSENT_WITHDRAWN', purgeAfter: '2027-03-05', pointBalance: null, today: null })]);
    await render(<GuardianHomePage />);

    const card = await waitFor(() => document.querySelector<HTMLElement>('[data-testid="child-card"]'));
    expect(card.tagName).toBe('DIV');
    expect(textOf(card.querySelector('[data-testid="child-status"]')!)).toBe('동의 철회됨 · 3월 5일 파기 예정');
    expect(textOf(card)).not.toContain('포인트');
    expect(card.querySelector('[data-testid="child-today"]')).toBeNull();
  });
});

describe('자녀 연결', () => {
  const page = () => (
    <Routes>
      <Route path="/guardian/link" element={<GuardianLinkPage />} />
      <Route path="/guardian/children/:studentId" element={<Where />} />
    </Routes>
  );
  const submit = async (code: string) => {
    await type(document.getElementById('link-code') as HTMLInputElement, code);
    await click(button('연결하기')!);
  };

  it('코드를 넣으면 연결하고 그 자녀 화면으로', async () => {
    api.linkChild.mockResolvedValue(child());
    await render(page(), { path: '/guardian/link' });
    await submit('abcde-fgh23');

    expect(api.linkChild).toHaveBeenCalledWith('abcde-fgh23');
    expect(await where()).toBe('/guardian/children/7 김민준 학생과 연결됐어요.');
  });

  it('맞지 않는 코드(G001)는 이유와 상관없이 한 문구', async () => {
    api.linkChild.mockRejectedValue(new ApiError(400, 'G001', '연결 코드가 맞지 않거나 만료되었습니다.'));
    await render(page(), { path: '/guardian/link' });
    await submit('ABCDEFGH23');

    expect(textOf(await waitFor(() => document.querySelector('[role="alert"]')))).toBe('코드를 다시 확인해 주세요.');
  });

  it('너무 많이 틀리면(429) 잠시 후 다시', async () => {
    api.linkChild.mockRejectedValue(new ApiError(429, 'C008', '요청이 너무 많습니다.', [], 1800));
    await render(page(), { path: '/guardian/link' });
    await submit('ABCDEFGH23');

    expect(textOf(await waitFor(() => document.querySelector('[role="alert"]')))).toBe('잠시 후 다시 시도해 주세요. (30분 후)');
  });
});

describe('자녀 홈', () => {
  const page = () => (
    <Routes>
      <Route path="/guardian/children/:studentId" element={<GuardianChildPage />} />
      <Route path="/guardian" element={<Where />} />
    </Routes>
  );

  it('오늘·출석 달력(수업 회차별 판정)·포인트·쿠폰, 생년월일은 어디에도 없다', async () => {
    await render(page(), { path: '/guardian/children/7' });

    const day = await waitFor(() => document.querySelector<HTMLElement>('[data-testid="child-session"]'));
    expect(textOf(day)).toContain('수학');
    expect(textOf(day)).toContain('15:00–16:00');
    expect(textOf(day)).toContain('출석');
    expect(textOf(day)).toContain('14:55 등원 · 16:05 하원');
    expect(textOf(document.querySelector('[data-testid="child-today"]')!)).toBe('14:55 등원 · 학원에 있어요');
    const cell = document.querySelector<HTMLElement>('[data-date="2027-03-01"]')!;
    expect(cell.getAttribute('aria-label')).toContain('수업 1개 결석');

    await click(document.querySelector('[data-date="2027-03-03"]')!);
    expect(textOf(document.querySelector('[data-testid="child-attendance-day"]')!)).toContain('이날은 수업이 없어요.');

    const pointsBox = await waitFor(() => document.querySelector<HTMLElement>('[data-testid="child-points"]'));
    expect(textOf(pointsBox)).toContain('120점');
    // 다음 목표는 교환 상품 기준, 규칙은 이름 대신 내용
    expect(textOf(document.querySelector('[data-testid="child-next-goal"]')!)).toBe('간식 1개까지 10점 남았어요 (출석 약 1번)');
    expect(textOf(document.querySelector('[data-testid="child-progress"]')!)).toBe('출석 10번마다 +100점 · 3번 더');
    const ledger = textOf(document.querySelector('[data-testid="child-ledger"]')!);
    expect(ledger).toContain('+20');
    expect(ledger).toContain('출석 포인트 · 출석 1번');
    const coupon = textOf(document.querySelector('[data-testid="child-coupon"]')!);
    for (const part of ['간식 쿠폰', 'K7QX2M9P', '사용 가능', '3월 31일까지']) expect(coupon).toContain(part);
    expect(document.body.textContent).not.toContain('생년월일');
  });

  it('연결 해제는 확인 뒤, 내 자녀로 돌아간다', async () => {
    await render(page(), { path: '/guardian/children/7' });
    await waitFor(() => button('연결 해제'));

    await click(button('연결 해제')!);
    const d = await waitFor(dialog);
    expect(textOf(d)).toContain('김민준 학생과 연결을 해제할까요?');
    await click(button('연결 해제', d)!);

    expect(api.unlinkChild).toHaveBeenCalledWith(7);
    expect(await where()).toBe('/guardian 김민준 학생과 연결을 해제했어요.');
  });
});

describe('알림', () => {
  it('첫 쪽을 보여 주고 읽음 처리(배지 0), "더 보기"로 다음 쪽을 이어 붙인다', async () => {
    api.getChildren.mockResolvedValue([child({ unreadCount: 2 })]);
    api.getFeed.mockImplementation((cursor?: string | null) => Promise.resolve(cursor
      ? { items: [feedItem(1)], unreadCount: 0, nextCursor: null }
      : { items: [feedItem(3, true), feedItem(2, true)], unreadCount: 2, nextCursor: '2027-03-02T12:00_POINTS_5' }));
    await render(<GuardianFeedPage />);

    const items = await waitFor(() => {
      const found = document.querySelectorAll<HTMLElement>('[data-testid="feed-item"]');
      return found.length === 2 ? [...found] : null;
    });
    expect(textOf(items[0])).toContain('김민준 직접 지급 +1점 · 칭찬 3');
    expect(items[0].dataset.unread).toBe('true');
    await waitFor(() => api.markFeedSeen.mock.calls.length > 0);
    await waitFor(() => !document.querySelector('[data-testid="unread-badge"]'));
    for (const nav of ['보호자 메뉴', '보호자 하단 메뉴']) {
      expect(document.querySelector(`nav[aria-label="${nav}"] a[href="/guardian/feed"]`)!.getAttribute('aria-label')).toBe('알림');
    }

    // jsdom에는 IntersectionObserver가 없어 버튼으로
    await click(button('더 보기')!);
    await waitFor(() => document.querySelectorAll('[data-testid="feed-item"]').length === 3);
    expect(api.getFeed).toHaveBeenLastCalledWith('2027-03-02T12:00_POINTS_5');
    expect(button('더 보기')).toBeNull();
    expect(document.querySelector('[role="status"].sr-only')!.textContent).toBe('알림 1개를 더 불러왔어요');
  });

  it('안 읽은 알림이 없으면 읽음 처리를 보내지 않는다', async () => {
    api.getFeed.mockResolvedValue({ items: [feedItem(1)], unreadCount: 0, nextCursor: null });
    await render(<GuardianFeedPage />);
    await waitFor(() => document.querySelector('[data-testid="feed-item"]'));
    expect(api.markFeedSeen).not.toHaveBeenCalled();
  });
});

describe('보호자 동의', () => {
  const page = () => (
    <Routes>
      <Route path="/guardian/children/:studentId/consent" element={<GuardianConsentPage />} />
      <Route path="/guardian" element={<Where />} />
    </Routes>
  );

  it('동의서 문안(학원이 인쇄하는 것과 같은)을 보여 주고 지금 버전으로 동의한다', async () => {
    api.grantChildConsent.mockResolvedValue({ ...consentForm, myConsent: { consentVersion: '2026-12-v3', agreedAt: '2027-03-02T10:00:00', upToDate: true } });
    await render(page(), { path: '/guardian/children/7/consent' });

    await waitFor(() => document.querySelector('[data-testid="consent-form"]'));
    expect(textOf(document.querySelector('[data-testid="consent-form"]')!)).toContain('한빛학원');
    // 인쇄용 서명란(학생 이름·보호자 이름·날짜·서명)은 화면에서는 숨기고 인쇄할 때만
    expect(document.querySelector('[data-testid="consent-signature"]')!.className).toContain('hidden print:block');
    await click(button('위 내용에 동의합니다')!);
    expect(api.grantChildConsent).toHaveBeenCalledWith(7, '2026-12-v3');
    await waitFor(() => textOf(document.querySelector('[data-testid="my-consent"]')!).includes('3월 2일에 앱으로 동의했어요'));
    expect(button('위 내용에 동의합니다')).toBeNull();
  });

  it('철회는 두 번 확인한다: 1단계에서 취소하면 아무 일도 없다', async () => {
    await render(page(), { path: '/guardian/children/7/consent' });
    await waitFor(() => button('동의 철회'));

    await click(button('동의 철회')!);
    const first = await waitFor(dialog);
    expect(textOf(first)).toContain('철회하면 출석·포인트가 바로 멈추고, 3일이 지난 뒤 기록이 모두 지워져요. 되돌리려면 학원에 서면 동의를 다시 해야 해요.');
    await click(button('닫기', first)!);
    await waitFor(() => !dialog());
    expect(api.withdrawChildConsent).not.toHaveBeenCalled();
  });

  it('두 번 확인하면 철회하고, 파기 예정일은 서버 응답 날짜로 알린다', async () => {
    // 서버 날짜가 상수(3일)와 달라도 서버 날짜를 쓴다
    api.withdrawChildConsent.mockResolvedValue(child({ status: 'CONSENT_WITHDRAWN', purgeAfter: '2027-03-06' }));
    await render(page(), { path: '/guardian/children/7/consent' });
    await waitFor(() => button('동의 철회'));

    await click(button('동의 철회')!);
    await click(button('다음', (await waitFor(dialog))!)!);
    const second = await waitFor(() => (dialog() && textOf(dialog()!).includes('정말 철회할까요?') ? dialog() : null));
    expect(textOf(second)).toContain('학원과 연결된 다른 보호자에게도 철회가 알려져요');
    await click(button('동의 철회', second)!);

    expect(api.withdrawChildConsent).toHaveBeenCalledWith(7);
    expect(await where()).toBe('/guardian 동의를 철회했어요 · 3월 6일 파기 예정');
  });
});
