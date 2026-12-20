import { useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router';
import {
  Briefcase, CalendarDays, ChevronRight, Coins, FileText, Gift, GraduationCap, KeyRound, Plus, School, Settings, Users, Wallet,
} from 'lucide-react';
import type { ErrorView } from '@/api/errorMessage';
import { getFormerStores, type FormerStore } from '@/api/payroll';
import { getMyStores, type MyStore } from '@/api/store';
import { AppShell, PendingBadge, RoleBadge } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { canManageStore, canUseWork } from '@/lib/storeRole';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { termsFor } from '@/lib/orgTerms';
import { OrgTermsProvider } from '@/components/ui/org-terms-provider';

export default function StoreSelectPage() {
  const handleError = useApiErrorHandler();
  // notice: 가입 신청 완료 등 안내, alert: 다른 화면에서 403으로 돌아온 경우
  const { notice, alert } = (useLocation().state as { notice?: string; alert?: string } | null) ?? {};
  const [stores, setStores] = useState<MyStore[] | null>(null);
  const [formerStores, setFormerStores] = useState<FormerStore[]>([]);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    getMyStores()
      .then((result) => !ignore && setStores(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    // 퇴사한 곳의 명세서 (부가 정보라 실패해도 화면은 그린다)
    getFormerStores()
      .then((result) => !ignore && setFormerStores(result))
      .catch(() => undefined);
    return () => {
      ignore = true;
    };
  }, [handleError]);

  return (
    <AppShell title="내 일터" description="들어갈 곳을 고르세요" wide>
      {alert && (
        <p role="alert" className="rounded-2xl bg-destructive/10 px-4 py-3 text-sm text-destructive">{alert}</p>
      )}
      {notice && (
        <p role="status" className="rounded-2xl bg-violet-500/10 px-4 py-3 text-sm text-violet-600">{notice}</p>
      )}
      <FormError message={error?.message} details={error?.details} />

      {stores === null && !error && <p className="text-muted-foreground">불러오는 중...</p>}

      {stores?.length === 0 && <EmptyStores />}

      {stores && stores.length > 0 && (
        <>
          <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {stores.map((store) => <StoreCard key={store.storeId} store={store} />)}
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

// 승인된 매장은 근무·쿠폰 링크와 사용 가능 쿠폰 수, MANAGER 이상은 근무표·매장 관리 링크도 보인다. 승인 전이면 안내만 보여 준다
function StoreCard({ store }: { store: MyStore }) {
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

      {canUseWork(store.status) && store.type === 'ACADEMY' ? (
        <AcademyCardLinks store={store} />
      ) : canUseWork(store.status) ? (
        <nav aria-label={`${store.name} 메뉴`} className="mt-auto flex flex-wrap gap-1 -mx-2">
          <Link to={`${base}/work`} className={CARD_LINK}>
            <Briefcase className="h-4 w-4" /> 근무 <ChevronRight className="h-4 w-4" />
          </Link>
          <Link to={`${base}/coupons`} className={CARD_LINK}>
            <Gift className="h-4 w-4" /> {manageable ? '쿠폰 관리' : '내 쿠폰'} <ChevronRight className="h-4 w-4" />
          </Link>
          <Link to={`${base}/payroll`} className={CARD_LINK}>
            <Wallet className="h-4 w-4" /> {store.role === 'OWNER' ? '급여' : '내 명세서'} <ChevronRight className="h-4 w-4" />
          </Link>
          {manageable && (
            <>
              <Link to={`${base}/schedules`} className={CARD_LINK}>
                <CalendarDays className="h-4 w-4" /> 근무표 <ChevronRight className="h-4 w-4" />
              </Link>
              <Link to={`${base}/manage`} className={CARD_LINK}>
                <Settings className="h-4 w-4" /> {terms.org} 관리 <ChevronRight className="h-4 w-4" />
              </Link>
            </>
          )}
        </nav>
      ) : (
        <p className="mt-auto text-sm text-muted-foreground">관리자가 승인하면 이용할 수 있어요.</p>
      )}
    </li>
    </OrgTermsProvider>
  );
}

// 학원 카드: 원장·실장은 학생 중심(오늘 출석이 첫 링크), 강사는 내 근무가 첫 링크
function AcademyCardLinks({ store }: { store: MyStore }) {
  const base = `/stores/${store.storeId}`;
  const links: { to: string; label: string; icon: typeof Briefcase }[] = canManageStore(store.role, store.status)
    ? [
      { to: 'today', label: '오늘 출석', icon: CalendarDays },
      { to: 'students', label: '학생', icon: GraduationCap },
      { to: 'classes', label: '반·시간표', icon: School },
      { to: 'points', label: '포인트', icon: Coins },
      { to: 'schedules', label: '강사 관리', icon: Users },
      { to: 'manage', label: '학원 관리', icon: Settings },
    ]
    : [
      { to: 'work', label: '내 근무', icon: Briefcase },
      { to: 'my-classes', label: '담당 반', icon: School },
      { to: 'coupons', label: '내 쿠폰', icon: Gift },
      { to: 'payroll', label: '내 명세서', icon: Wallet },
    ];
  return (
    <nav aria-label={`${store.name} 메뉴`} className="mt-auto flex flex-wrap gap-1 -mx-2">
      {links.map(({ to, label, icon: Icon }) => (
        <Link key={to} to={`${base}/${to}`} className={CARD_LINK}>
          <Icon className="h-4 w-4" /> {label} <ChevronRight className="h-4 w-4" />
        </Link>
      ))}
    </nav>
  );
}

function EmptyStores() {
  return (
    <div className="flex flex-col gap-4">
      <p className="text-muted-foreground">아직 소속된 곳이 없어요. 매장이나 학원을 만들거나 받은 초대 코드로 가입하세요.</p>
      <div className="grid gap-4 sm:grid-cols-2">
        <Link to="/stores/new" className="flex flex-col gap-2 rounded-3xl border border-border p-6 hover:border-violet-400/70 hover:bg-violet-500/5 transition-colors">
          <Plus className="h-6 w-6 text-violet-500" />
          <span className="text-lg font-semibold">매장·학원 만들기</span>
          <span className="text-sm text-muted-foreground">사장님·원장님이라면 매장이나 학원을 등록하고 함께 일할 사람을 초대하세요.</span>
        </Link>
        <Link to="/stores/join" className="flex flex-col gap-2 rounded-3xl border border-border p-6 hover:border-violet-400/70 hover:bg-violet-500/5 transition-colors">
          <KeyRound className="h-6 w-6 text-violet-500" />
          <span className="text-lg font-semibold">초대 코드로 가입하기</span>
          <span className="text-sm text-muted-foreground">초대해 준 분께 받은 초대 코드를 입력하세요.</span>
        </Link>
      </div>
    </div>
  );
}
