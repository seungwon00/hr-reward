// @vitest-environment jsdom
import { Route, Routes, useLocation } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { GuardianChild } from '@/api/guardian';
import type { MyStore, StoreRole, StoreType } from '@/api/store';
import StoreSelectPage from '@/pages/StoreSelectPage';
import { ApiError } from '@/api/client';
import { button, cleanup, click, dialog, render, textOf, waitFor } from '@/test/dom';

const api = vi.hoisted(() => ({
  getMyStores: vi.fn(), getFormerStores: vi.fn(), getMe: vi.fn(), getChildren: vi.fn(), leaveStore: vi.fn(),
}));
vi.mock('@/api/store', async (original) => ({
  ...(await original<typeof import('@/api/store')>()), getMyStores: api.getMyStores, leaveStore: api.leaveStore,
}));
vi.mock('@/api/payroll', async (original) => ({ ...(await original<typeof import('@/api/payroll')>()), getFormerStores: api.getFormerStores }));
vi.mock('@/api/user', () => ({ getMe: api.getMe }));
vi.mock('@/api/guardian', async (original) => ({ ...(await original<typeof import('@/api/guardian')>()), getChildren: api.getChildren }));

const store = (storeId: number, type: StoreType, role: StoreRole, over: Partial<MyStore> = {}): MyStore => ({
  storeId, name: `일터${storeId}`, type, role, status: 'ACTIVE', pendingCount: null, memberCount: null,
  availableCouponCount: null, ...over,
});

beforeEach(() => {
  localStorage.setItem('hr-reward.menu-notice.v1', 'seen');
  api.getFormerStores.mockResolvedValue([]);
  api.getChildren.mockResolvedValue([]);
  api.getMe.mockResolvedValue({ userId: 1, name: '김사장', email: 'a@example.com', emailVerified: true });
});
afterEach(() => {
  cleanup();
  localStorage.clear();
  vi.clearAllMocks();
});

const cards = () => [...document.querySelectorAll<HTMLElement>('main ul > li')].filter((li) => !li.getAttribute('aria-hidden'));

describe('내 일터 카드 (jsdom, 설계 2.1)', () => {
  it('카드는 들어가기 + 역할. 들어가기는 역할별 첫 화면, 메뉴 링크 목록은 없다', async () => {
    api.getMyStores.mockResolvedValue([
      store(1, 'STORE', 'OWNER', { pendingCount: 2, memberCount: 5 }),
      store(2, 'STORE', 'EMPLOYEE', { availableCouponCount: 3 }),
      store(3, 'ACADEMY', 'MANAGER', { pendingCount: 0, memberCount: 4 }),
      store(4, 'ACADEMY', 'EMPLOYEE'),
    ]);
    await render(<StoreSelectPage />);
    await waitFor(() => document.querySelectorAll('[data-testid="enter-store"]').length === 4);

    const enter = [...document.querySelectorAll('[data-testid="enter-store"]')].map((a) => a.getAttribute('href'));
    expect(enter).toEqual(['/stores/1/today', '/stores/2/work', '/stores/3/today', '/stores/4/work']);
    expect(document.querySelector('nav[aria-label$="메뉴"]')).toBeNull();
    expect(textOf(cards()[0])).toContain('사장님');
    expect(textOf(cards()[2])).toContain('실장님');
    expect(textOf(cards()[3])).toContain('강사');
  });

  it('기존 배지(구성원 수·승인 대기·사용 가능 쿠폰)는 그대로', async () => {
    api.getMyStores.mockResolvedValue([
      store(1, 'STORE', 'OWNER', { pendingCount: 2, memberCount: 5 }),
      store(2, 'STORE', 'EMPLOYEE', { availableCouponCount: 3 }),
    ]);
    await render(<StoreSelectPage />);
    await waitFor(() => document.querySelector('[data-testid="enter-store"]'));

    expect(textOf(cards()[0])).toContain('직원 5명');
    expect(textOf(cards()[0])).toContain('승인 대기 2명');
    expect(document.querySelector('[data-testid="coupon-count"]')!.getAttribute('href')).toBe('/stores/2/coupons');
  });

  it('승인 전이면 들어가기 대신 안내', async () => {
    api.getMyStores.mockResolvedValue([store(1, 'STORE', 'EMPLOYEE', { status: 'PENDING' })]);
    await render(<StoreSelectPage />);
    await waitFor(() => textOf(document.body).includes('관리자가 승인하면'));
    expect(document.querySelector('[data-testid="enter-store"]')).toBeNull();
  });

  it('불러오는 중에는 자리 맞춤 블록, 소속이 없으면 빈 화면과 다음 행동', async () => {
    let resolve: (stores: MyStore[]) => void = () => undefined;
    api.getMyStores.mockReturnValue(new Promise((r) => { resolve = r; }));
    await render(<StoreSelectPage />);
    expect(document.querySelector('[data-testid="loading"]')!.getAttribute('aria-busy')).toBe('true');

    resolve([]);
    const empty = await waitFor(() => document.querySelector<HTMLElement>('[data-testid="empty-state"]'));
    expect(textOf(empty)).toContain('아직 소속된 곳이 없어요');
    expect([...empty.querySelectorAll('a')].map((a) => a.getAttribute('href'))).toEqual(['/stores/new', '/stores/join', '/guardian/link']);
    expect(empty.querySelector('svg')!.getAttribute('aria-hidden')).toBe('true');
  });

  it('화면 이름은 h1 "내 일터"', async () => {
    api.getMyStores.mockResolvedValue([]);
    await render(<StoreSelectPage />);
    expect(document.querySelector('h1')!.textContent).toBe('내 일터');
  });
});

const child = (studentId: number, name: string, unreadCount = 0): GuardianChild => ({
  studentId, name, storeId: 9, academyName: '한빛학원', status: 'ACTIVE', purgeAfter: null, pointBalance: 0,
  today: null, unreadCount,
});

function Where() {
  return <p data-testid="where">{useLocation().pathname}</p>;
}

describe('로그인 후 첫 화면 (보호자)', () => {
  it('소속된 곳이 없고 자녀가 있으면 /guardian으로', async () => {
    api.getMyStores.mockResolvedValue([]);
    api.getChildren.mockResolvedValue([child(7, '김민준')]);
    await render(
      <Routes>
        <Route path="/stores" element={<StoreSelectPage />} />
        <Route path="/guardian" element={<Where />} />
      </Routes>, { path: '/stores' });

    expect(textOf(await waitFor(() => document.querySelector('[data-testid="where"]'))!)).toBe('/guardian');
  });

  it('둘 다 있으면 내 일터에 "내 자녀" 카드 (새 알림 수와 함께)', async () => {
    api.getMyStores.mockResolvedValue([store(1, 'STORE', 'EMPLOYEE')]);
    api.getChildren.mockResolvedValue([child(7, '김민준', 2), child(8, '김서연', 1)]);
    await render(<StoreSelectPage />);

    const card = await waitFor(() => document.querySelector<HTMLAnchorElement>('[data-testid="my-children-card"]'));
    expect(card.getAttribute('href')).toBe('/guardian');
    expect(textOf(card)).toContain('김민준, 김서연');
    expect(textOf(card)).toContain('새 알림 3개');
    expect(document.querySelectorAll('[data-testid="enter-store"]')).toHaveLength(1);
  });

  it('자녀 목록을 못 불러와도 내 일터는 그대로', async () => {
    api.getMyStores.mockResolvedValue([store(1, 'STORE', 'EMPLOYEE')]);
    api.getChildren.mockRejectedValue(new Error('down'));
    await render(<StoreSelectPage />);

    await waitFor(() => document.querySelector('[data-testid="enter-store"]'));
    expect(document.querySelector('[data-testid="my-children-card"]')).toBeNull();
  });
});

describe('매장 나가기 (#16)', () => {
  const leaveButtons = () => [...document.querySelectorAll<HTMLButtonElement>('[data-testid="leave-store"]')];

  it('사장님 카드에는 버튼이 없고, 매니저·직원·학원은 "이 매장/학원 나가기"', async () => {
    api.getMyStores.mockResolvedValue([
      store(1, 'STORE', 'OWNER'), store(2, 'STORE', 'EMPLOYEE'), store(3, 'ACADEMY', 'MANAGER'),
      store(4, 'STORE', 'EMPLOYEE', { status: 'PENDING' }),
    ]);
    await render(<StoreSelectPage />);
    await waitFor(() => document.querySelectorAll('[data-testid="enter-store"]').length === 3);

    expect(cards()[0].querySelector('[data-testid="leave-store"]')).toBeNull();
    expect(leaveButtons().map(textOf)).toEqual(['이 매장 나가기 (일터2)', '이 학원 나가기 (일터3)']);
  });

  it('확인 다이얼로그(재가입 안내 + 명세서는 퇴사한 곳에서) 뒤 호출하고 목록을 다시 불러온다', async () => {
    api.getMyStores.mockResolvedValueOnce([store(2, 'STORE', 'EMPLOYEE')]).mockResolvedValue([]);
    api.leaveStore.mockResolvedValue(undefined);
    await render(<StoreSelectPage />);
    await click(await waitFor(() => leaveButtons()[0]));

    const d = await waitFor(dialog);
    expect(textOf(d)).toContain('일터2에서 나갈까요?');
    expect(textOf(d)).toContain('다시 들어오려면 새 초대 코드로 신청해야 해요.');
    expect(textOf(d)).toContain('나가도 지금까지 받은 임금명세서는 ‘퇴사한 곳’에서 계속 볼 수 있어요.');
    await click(button('매장 나가기', d)!);

    await waitFor(() => api.leaveStore.mock.calls.length === 1);
    expect(api.leaveStore).toHaveBeenCalledWith(2);
    await waitFor(() => document.querySelector('[role="status"]')?.textContent?.includes('일터2에서 나왔어요.'));
    expect(api.getMyStores).toHaveBeenCalledTimes(2);
    expect(api.getFormerStores).toHaveBeenCalledTimes(2);
  });

  it('취소하면 호출하지 않는다', async () => {
    api.getMyStores.mockResolvedValue([store(2, 'STORE', 'EMPLOYEE')]);
    await render(<StoreSelectPage />);
    await click(await waitFor(() => leaveButtons()[0]));
    await click(button('닫기', await waitFor(dialog))!);
    expect(api.leaveStore).not.toHaveBeenCalled();
  });

  it('서버가 막으면(409 M002) 그 문구를 보인다', async () => {
    api.getMyStores.mockResolvedValue([store(2, 'STORE', 'EMPLOYEE')]);
    api.leaveStore.mockRejectedValue(new ApiError(409, 'M002', '소유자는 퇴사 처리할 수 없습니다.'));
    await render(<StoreSelectPage />);
    await click(await waitFor(() => leaveButtons()[0]));
    await click(button('매장 나가기', await waitFor(dialog))!);
    await waitFor(() => document.body.textContent?.includes('소유자는 퇴사 처리할 수 없습니다.'));
  });
});
