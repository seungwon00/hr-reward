import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { LogOut, Store } from 'lucide-react';
import { logout } from '@/api/auth';
import type { MemberStatus, StoreRole } from '@/api/store';
import { buttonStyles } from '@/components/ui/button-styles';
import { ROLE_LABEL } from '@/lib/storeRole';

// 로그인 이후 화면 공통 레이아웃과 작은 UI 조각. 로그인 화면과 같은 톤(rounded-2xl, violet 포인트)을 쓴다

export function AppShell({ title, description, wide = false, children }: {
  title: React.ReactNode;
  description?: React.ReactNode;
  /** 카드 그리드처럼 넓게 쓰는 화면 */
  wide?: boolean;
  children: React.ReactNode;
}) {
  const width = wide ? 'max-w-6xl' : 'max-w-4xl';
  const navigate = useNavigate();
  const [loggingOut, setLoggingOut] = useState(false);

  const handleLogout = async () => {
    setLoggingOut(true);
    await logout();
    navigate('/login', { replace: true });
  };

  return (
    <div className="min-h-[100dvh] font-geist">
      <header className="border-b border-border">
        <div className={`mx-auto flex ${width} items-center justify-between px-6 py-4`}>
          <Link to="/stores" className="flex items-center gap-2 font-semibold">
            <span className="flex h-8 w-8 items-center justify-center rounded-xl bg-gradient-to-br from-violet-600 to-sky-400 text-white">
              <Store className="h-4 w-4" />
            </span>
            HR Reward
          </Link>
          <button type="button" onClick={handleLogout} disabled={loggingOut} className={`${buttonStyles.secondary} flex items-center gap-2`}>
            <LogOut className="h-4 w-4" />
            {loggingOut ? '로그아웃 중...' : '로그아웃'}
          </button>
        </div>
      </header>
      <main className={`mx-auto flex ${width} flex-col gap-8 px-6 py-10`}>
        <div className="flex flex-col gap-2">
          <h1 className="text-4xl font-light tracking-tighter">{title}</h1>
          {description && <p className="text-muted-foreground">{description}</p>}
        </div>
        {children}
      </main>
    </div>
  );
}

export const RoleBadge = ({ role }: { role: StoreRole }) => (
  <span className={`rounded-full px-2.5 py-0.5 text-xs font-medium ${
    role === 'EMPLOYEE' ? 'bg-foreground/5 text-muted-foreground' : 'bg-violet-500/10 text-violet-600'
  }`}>
    {ROLE_LABEL[role]}
  </span>
);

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
