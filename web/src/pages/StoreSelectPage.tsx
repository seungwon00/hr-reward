import { useEffect, useState } from 'react';
import { Link, Navigate, useLocation } from 'react-router';
import { ArrowRight, Baby, ChevronRight, FileText, Gift, KeyRound, Plus, Users } from 'lucide-react';
import type { ErrorView } from '@/api/errorMessage';
import { getChildren, type GuardianChild } from '@/api/guardian';
import { getFormerStores, type FormerStore } from '@/api/payroll';
import { getMyStores, leaveStore, type MyStore } from '@/api/store';
import { EmptyWorkplace } from '@/components/illustrations/empty-workplace';
import { AppShell, PendingBadge, RoleBadge } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { EmptyState } from '@/components/ui/empty-state';
import { MenuNotice } from '@/components/ui/menu-notice';
import { PageHeader } from '@/components/ui/page-header';
import { Skeleton } from '@/components/ui/skeleton';
import { GUARDIAN_LINK_PATH, opensGuardianHome, unreadTotal } from '@/lib/guardian';
import { homePathOf } from '@/lib/storeNav';
import { canManageStore, canUseWork } from '@/lib/storeRole';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';
import { termsFor } from '@/lib/orgTerms';
import { OrgTermsProvider } from '@/components/ui/org-terms-provider';

export default function StoreSelectPage() {
  const handleError = useApiErrorHandler();
  // notice: 가입 신청 완료 등 안내, alert: 다른 화면에서 403으로 돌아온 경우
  const { notice, alert } = (useLocation().state as { notice?: string; alert?: string } | null) ?? {};
  const [stores, setStores] = useState<MyStore[] | null>(null);
  const [formerStores, setFormerStores] = useState<FormerStore[]>([]);
  // 보호자로 연결된 자녀 (부가 정보라 실패하면 없는 것으로)
  const [children, setChildren] = useState<GuardianChild[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [confirm, confirmDialog] = useConfirm();
  const [leftNotice, setLeftNotice] = useState<string | null>(null);
  // 나가기 뒤 목록·퇴사한 곳을 다시 불러온다
  const [version, setVersion] = useState(0);

  useEffect(() => {
    let ignore = false;
    getMyStores()
      .then((result) => !ignore && setStores(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    // 퇴사한 곳의 명세서 (부가 정보라 실패해도 화면은 그린다)
    getFormerStores()
      .then((result) => !ignore && setFormerStores(result))
      .catch(() => undefined);
    getChildren()
      .then((result) => !ignore && setChildren(result))
      .catch(() => !ignore && setChildren([]));
    return () => {
      ignore = true;
    };
  }, [handleError, version]);

  // 사장님이 아닌 곳에서만 버튼이 보인다 (#16). 서버가 막으면(409 M002 등) 그 문구를 보인다
  const leave = async (store: MyStore) => {
    const terms = termsFor(store.type);
    const ok = await confirm({
      title: `${store.name}에서 나갈까요?`,
      description: <>
        다시 들어오려면 새 초대 코드로 신청해야 해요.<br />
        나가도 지금까지 받은 임금명세서는 &lsquo;퇴사한 곳&rsquo;에서 계속 볼 수 있어요.
      </>,
      confirmLabel: `${terms.org} 나가기`,
      danger: true,
    });
    if (!ok) return;
    setError(null);
    setLeftNotice(null);
    try {
      await leaveStore(store.storeId);
      setLeftNotice(`${store.name}에서 나왔어요.`);
      setVersion((v) => v + 1);
    } catch (e) {
      setError(handleError(e));
    }
  };

  // 로그인 후 첫 화면: 소속된 곳이 없고 자녀만 있으면 보호자 홈으로 (안내 문구는 그대로 넘긴다)
  if (stores && children && opensGuardianHome(stores, children)) {
    return <Navigate to="/guardian" replace state={notice ? { notice } : null} />;
  }
  const ready = stores !== null && children !== null;

  return (
    <AppShell header={<PageHeader title="내 일터" description="들어갈 곳을 고르세요." />} wide>
      <MenuNotice />
      {confirmDialog}
      {alert && (
        <p role="alert" className="rounded-2xl bg-destructive/10 px-4 py-3 text-sm text-destructive">{alert}</p>
      )}
      {(leftNotice ?? notice) && (
        <p role="status" className="rounded-2xl bg-violet-500/10 px-4 py-3 text-sm text-violet-600">{leftNotice ?? notice}</p>
      )}
      <FormError message={error?.message} details={error?.details} />

      {!ready && !error && <StoreCardsLoading />}

      {ready && children.length > 0 && <MyChildrenCard list={children} />}

      {ready && stores.length === 0 && <EmptyStores />}

      {stores && stores.length > 0 && (
        <>
          <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {stores.map((store) => <StoreCard key={store.storeId} store={store} onLeave={() => void leave(store)} />)}
          </ul>
          <div className="flex flex-wrap gap-3">
            <Link to="/stores/new" className={`${buttonStyles.secondary} flex items-center gap-2`}>
              <Plus className="h-4 w-4" /> 매장·학원 만들기
            </Link>
            <Link to="/stores/join" className={`${buttonStyles.secondary} flex items-center gap-2`}>
              <KeyRound className="h-4 w-4" /> 초대 코드로 가입하기
            </Link>
          </div>
        </>
      )}

      {formerStores.length > 0 && <FormerStores stores={formerStores} />}
    </AppShell>
  );
}

// 퇴사한 매장: 본인 확정 임금명세서만 볼 수 있다 (퇴사 후 마지막 달 급여를 받는 경우)
export function FormerStores({ stores }: { stores: FormerStore[] }) {
  return (
    <section className="flex flex-col gap-3">
      <h2 className="text-sm font-medium text-muted-foreground">퇴사한 곳</h2>
      <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {stores.map((store) => (
          <li key={store.storeId} data-testid="former-store" className={`${CARD} opacity-90`}>
            <div className="flex items-start justify-between gap-3">
              <p className="text-lg font-semibold">{store.name}</p>
              <span className="rounded-full bg-foreground/5 px-2.5 py-0.5 text-xs font-medium text-muted-foreground">퇴사</span>
            </div>
            <p className="flex items-center gap-1.5 text-sm text-muted-foreground">
              <FileText className="h-4 w-4" /> 확정 명세서 {store.statementCount}건
            </p>
            <nav aria-label={`${store.name} 메뉴`} className="mt-auto flex flex-wrap gap-1 -mx-2">
              <Link to={`/stores/${store.storeId}/payroll`} className={CARD_LINK}>
                <FileText className="h-4 w-4" /> 명세서 보기 <ChevronRight className="h-4 w-4" />
              </Link>
            </nav>
          </li>
        ))}
      </ul>
    </section>
  );
}

const CARD = 'flex h-full flex-col gap-4 rounded-3xl border border-border p-6';

const CARD_LINK = 'flex items-center gap-1 rounded-xl px-2 py-1 text-sm font-medium text-violet-600 hover:bg-violet-500/10 focus-visible:outline-2 focus-visible:outline-violet-500';

// 카드는 들어가기 + 역할만 (메뉴는 들어간 뒤 lib/storeNav 한 곳). 배지(구성원 수·승인 대기·사용 가능 쿠폰)는 그대로 둔다.
// 승인 전이면 안내만 보여 준다
function StoreCard({ store, onLeave }: { store: MyStore; onLeave: () => void }) {
  const manageable = canManageStore(store.role, store.status);
  const base = `/stores/${store.storeId}`;
  const terms = termsFor(store.type);

  return (
    <OrgTermsProvider type={store.type}>
    <li className={CARD}>
      <div className="flex items-start justify-between gap-3">
        <div className="flex flex-col gap-1">
          <p className="text-lg font-semibold">{store.name}</p>
          <span className="text-xs text-muted-foreground">{terms.org}</span>
        </div>
        <div className="flex shrink-0 gap-1.5">
          <RoleBadge role={store.role} />
          <PendingBadge status={store.status} />
        </div>
      </div>

      {manageable && (
        <div className="flex flex-wrap items-center gap-2 text-sm">
          <span className="flex items-center gap-1.5 text-muted-foreground">
            <Users className="h-4 w-4" /> {terms.member} {store.memberCount ?? 0}명
          </span>
          {(store.pendingCount ?? 0) > 0 && (
            <span className="rounded-full bg-amber-500/10 px-2.5 py-0.5 text-xs font-medium text-amber-600">
              승인 대기 {store.pendingCount}명
            </span>
          )}
        </div>
      )}

      {(store.availableCouponCount ?? 0) > 0 && (
        <Link to={`${base}/coupons`} data-testid="coupon-count"
          className="flex w-fit items-center gap-1.5 rounded-full bg-violet-500/10 px-3 py-1 text-sm font-medium text-violet-700 hover:bg-violet-500/20 dark:text-violet-300">
          <Gift className="h-4 w-4" /> 사용 가능 쿠폰 {store.availableCouponCount}장
        </Link>
      )}

      {canUseWork(store.status) ? (
        <div className="mt-auto flex flex-wrap items-center justify-between gap-2">
          <Link to={`${base}/${homePathOf(store)}`} data-testid="enter-store"
            className={`${buttonStyles.primarySmall} flex w-fit items-center gap-1.5`}>
            들어가기<span className="sr-only"> ({store.name})</span> <ArrowRight className="h-4 w-4" aria-hidden="true" />
          </Link>
          {/* 사장님은 나갈 수 없어 버튼이 없다 */}
          {store.role !== 'OWNER' && (
            <button type="button" data-testid="leave-store" onClick={onLeave}
              className="rounded-xl px-2 py-1 text-sm text-muted-foreground hover:bg-destructive/10 hover:text-destructive focus-visible:outline-2 focus-visible:outline-destructive">
              이 {terms.org} 나가기<span className="sr-only"> ({store.name})</span>
            </button>
          )}
        </div>
      ) : (
        <p className="mt-auto text-sm text-muted-foreground">관리자가 승인하면 이용할 수 있어요.</p>
      )}
    </li>
    </OrgTermsProvider>
  );
}

function StoreCardsLoading() {
  return (
    <ul aria-busy="true" className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3" data-testid="loading">
      <li className="sr-only">불러오는 중</li>
      {[0, 1, 2].map((i) => (
        <li key={i} aria-hidden="true" className={CARD}>
          <Skeleton className="h-6 w-1/2" />
          <Skeleton className="h-4 w-1/3" />
          <Skeleton className="mt-auto h-9 w-28" />
        </li>
      ))}
    </ul>
  );
}

// 보호자이기도 하면 소속된 곳 위에 "내 자녀" 카드 (설계 6.6)
function MyChildrenCard({ list }: { list: GuardianChild[] }) {
  const unread = unreadTotal(list);
  return (
    <Link to="/guardian" data-testid="my-children-card"
      className="flex items-center gap-4 rounded-3xl border border-border p-5 hover:bg-foreground/5">
      <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-2xl bg-violet-500/10 text-violet-600">
        <Baby className="h-5 w-5" aria-hidden="true" />
      </span>
      <span className="flex min-w-0 flex-1 flex-col">
        <span className="font-semibold">내 자녀</span>
        <span className="truncate text-sm text-muted-foreground">
          {list.map((c) => c.name).join(', ')}{unread > 0 && ` · 새 알림 ${unread}개`}
        </span>
      </span>
      <ChevronRight className="h-5 w-5 text-muted-foreground" aria-hidden="true" />
    </Link>
  );
}

function EmptyStores() {
  return (
    <EmptyState illustration={EmptyWorkplace} title="아직 소속된 곳이 없어요"
      description="사장님·원장님이라면 매장이나 학원을 만들고, 초대를 받았다면 초대 코드로 가입하세요."
      action={(
        <>
          <Link to="/stores/new" className={`${buttonStyles.primarySmall} flex items-center gap-1.5`}>
            <Plus className="h-4 w-4" aria-hidden="true" /> 매장·학원 만들기
          </Link>
          <Link to="/stores/join" className={`${buttonStyles.secondary} flex items-center gap-1.5`}>
            <KeyRound className="h-4 w-4" aria-hidden="true" /> 초대 코드로 가입하기
          </Link>
          <Link to={GUARDIAN_LINK_PATH} data-testid="guardian-link-entry" className={`${buttonStyles.secondary} flex items-center gap-1.5`}>
            <Baby className="h-4 w-4" aria-hidden="true" /> 학부모이신가요? 자녀 연결하기
          </Link>
        </>
      )} />
  );
}
