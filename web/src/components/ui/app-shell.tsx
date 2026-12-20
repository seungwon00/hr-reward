import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { ChevronDown, LogOut, MonitorSmartphone, Store, UserRound } from 'lucide-react';
import { DropdownMenu } from 'radix-ui';
import { logout, logoutAll } from '@/api/auth';
import { toErrorView } from '@/api/errorMessage';
import type { MemberStatus, StoreRole, StoreType } from '@/api/store';
import { buttonStyles } from '@/components/ui/button-styles';
import { EmailVerificationBanner } from '@/components/ui/email-verification';
import { useCurrentUser } from '@/lib/currentUser';
import { useConfirm } from '@/lib/useConfirm';
import { OrgTermsProvider } from '@/components/ui/org-terms-provider';
import { useOrgTerms } from '@/lib/useOrgTerms';

// 로그인 이후 화면 공통 레이아웃과 작은 UI 조각. 로그인 화면과 같은 톤(rounded-2xl, violet 포인트)을 쓴다

export function AppShell({ title, description, header, nav, tabs, wide = false, storeType, children }: {
  /** 기존 제목 줄. header를 넘기면 쓰지 않는다 */
  title?: React.ReactNode;
  description?: React.ReactNode;
  /** 공통 페이지 헤더(PageHeader). 넘기면 title·description 대신 그린다 (설계 ui-refresh 3.1) */
  header?: React.ReactNode;
  /** 매장 하위 메뉴(StoreNav). 제목 위에 그린다 */
  nav?: React.ReactNode;
  /** 묶음 메뉴의 페이지 탭(StoreGroupTabs). 제목 아래에 그린다 (설계 ui-refresh 2.2) */
  tabs?: React.ReactNode;
  /** 카드 그리드처럼 넓게 쓰는 화면 */
  wide?: boolean;
  /** 매장 하위 화면이면 그 조직 종류. 아래 컴포넌트의 화면 용어(매장/학원, 직원/강사)를 정한다 */
  storeType?: StoreType;
  children: React.ReactNode;
}) {
  const width = wide ? 'max-w-6xl' : 'max-w-4xl';
  const navigate = useNavigate();
  const me = useCurrentUser();
  const [loggingOut, setLoggingOut] = useState(false);
  const [confirm, confirmDialog] = useConfirm();

  const handleLogout = async () => {
    setLoggingOut(true);
    await logout();
    navigate('/login', { replace: true });
  };

  const handleLogoutAll = async () => {
    if (!(await confirm({
      title: '모든 기기에서 로그아웃할까요?',
      description: '이 계정으로 로그인한 모든 기기(이 기기 포함)에서 로그아웃돼요.',
      confirmLabel: '모두 로그아웃',
    }))) return;
    setLoggingOut(true);
    try {
      await logoutAll();
      navigate('/login', { replace: true });
    } catch (error) {
      setLoggingOut(false);
      // 확인 버튼 하나짜리 알림
      await confirm({ title: '로그아웃하지 못했어요', description: toErrorView(error).message, confirmLabel: '확인', cancelLabel: null });
    }
  };

  return (
    <OrgTermsProvider type={storeType}>
    {/* 모바일 하단 탭(data-bottom-nav)이 있으면 본문이 가리지 않게 아래 여백 */}
    <div className="min-h-[100dvh] font-geist has-[[data-bottom-nav]]:pb-[calc(4.5rem+env(safe-area-inset-bottom))] md:has-[[data-bottom-nav]]:pb-0 print:pb-0">
      {confirmDialog}
      {/* 인쇄(임금명세서)에는 머리글·제목을 빼고 본문만 */}
      <header className="border-b border-border print:hidden">
        <div className={`mx-auto flex ${width} items-center justify-between px-6 py-4`}>
          {/* 좁은 화면(sm 미만)에서는 로고 글자를 숨기고 아이콘만 (화면 읽기 프로그램에는 이름을 남긴다) */}
          <Link to="/stores" className="flex items-center gap-2 font-semibold">
            <span className="flex h-8 w-8 items-center justify-center rounded-xl bg-gradient-to-br from-violet-600 to-sky-400 text-white">
              <Store className="h-4 w-4" aria-hidden="true" />
            </span>
            <span className="sr-only sm:not-sr-only">HR Reward</span>
          </Link>
          <div className="flex items-center gap-2">
            <UserMenu onLogout={handleLogout} onLogoutAll={handleLogoutAll} loggingOut={loggingOut} />
            <button type="button" onClick={handleLogout} disabled={loggingOut} aria-label="로그아웃"
              className={`${buttonStyles.secondary} flex items-center gap-2`}>
              <LogOut className="h-4 w-4" aria-hidden="true" />
              <span className="hidden sm:inline">{loggingOut ? '로그아웃 중...' : '로그아웃'}</span>
            </button>
          </div>
        </div>
      </header>
      <EmailVerificationBanner me={me} width={width} />
      <main className={`mx-auto flex ${width} flex-col gap-8 px-6 py-10 print:py-0`}>
        {nav}
        {header ?? (
          <div className="flex flex-col gap-2 print:hidden">
            <h1 className="text-4xl font-light tracking-tighter">{title}</h1>
            {description && <p className="text-muted-foreground">{description}</p>}
          </div>
        )}
        {tabs}
        {children}
      </main>
    </div>
    </OrgTermsProvider>
  );
}

// "이름 님" 버튼과 이름·이메일·로그아웃 메뉴. 사용자 정보를 불러오기 전에는 그리지 않는다
function UserMenu({ onLogout, onLogoutAll, loggingOut }: {
  onLogout: () => void;
  onLogoutAll: () => void;
  loggingOut: boolean;
}) {
  const me = useCurrentUser();
  if (!me) return null;
  return (
    <DropdownMenu.Root>
      <DropdownMenu.Trigger asChild>
        <button type="button" data-testid="user-menu"
          className="flex items-center gap-1.5 rounded-2xl px-3 py-2 text-sm font-medium hover:bg-foreground/5 data-[state=open]:bg-foreground/5">
          <UserRound className="h-4 w-4 text-violet-500" />
          <span className="max-w-32 truncate">{me.name}</span> 님
          <ChevronDown className="h-3.5 w-3.5 text-muted-foreground" />
        </button>
      </DropdownMenu.Trigger>
      <DropdownMenu.Portal>
        <DropdownMenu.Content align="end" sideOffset={6}
          className="z-50 min-w-56 rounded-2xl border border-border bg-popover p-1.5 text-popover-foreground shadow-xl">
          <div className="px-3 py-2">
            <p className="font-medium">{me.name}</p>
            <p className="truncate text-sm text-muted-foreground">{me.email}</p>
          </div>
          <DropdownMenu.Separator className="my-1 h-px bg-border" />
          <DropdownMenu.Item disabled={loggingOut} onSelect={onLogout}
            className="flex cursor-pointer items-center gap-2 rounded-xl px-3 py-2 text-sm outline-none data-[highlighted]:bg-foreground/5 data-[disabled]:opacity-60">
            <LogOut className="h-4 w-4" /> 로그아웃
          </DropdownMenu.Item>
          <DropdownMenu.Item disabled={loggingOut} onSelect={onLogoutAll}
            className="flex cursor-pointer items-center gap-2 rounded-xl px-3 py-2 text-sm text-destructive outline-none data-[highlighted]:bg-destructive/10 data-[disabled]:opacity-60">
            <MonitorSmartphone className="h-4 w-4" /> 모든 기기에서 로그아웃
          </DropdownMenu.Item>
        </DropdownMenu.Content>
      </DropdownMenu.Portal>
    </DropdownMenu.Root>
  );
}

export function RoleBadge({ role }: { role: StoreRole }) {
  const terms = useOrgTerms();
  return (
    <span className={`rounded-full px-2.5 py-0.5 text-xs font-medium ${
      role === 'EMPLOYEE' ? 'bg-foreground/5 text-muted-foreground' : 'bg-violet-500/10 text-violet-600'
    }`}>
      {terms.role[role]}
    </span>
  );
}

export const PendingBadge = ({ status }: { status: MemberStatus }) =>
  status === 'PENDING' ? (
    <span className="rounded-full bg-amber-500/10 px-2.5 py-0.5 text-xs font-medium text-amber-600">승인 대기</span>
  ) : null;

export const Panel = ({ title, action, children }: {
  title: string;
  action?: React.ReactNode;
  children: React.ReactNode;
}) => (
  <section className="rounded-3xl border border-border p-6">
    <div className="mb-5 flex items-center justify-between gap-4">
      <h2 className="text-lg font-semibold">{title}</h2>
      {action}
    </div>
    {children}
  </section>
);
