import { useEffect, useState, type ReactNode } from 'react';
import { Link } from 'react-router';
import { Bell, Baby, UserRound, type LucideIcon } from 'lucide-react';
import { getChildren } from '@/api/guardian';
import { AppShell } from '@/components/ui/app-shell';
import { PageHeader } from '@/components/ui/page-header';
import { unreadTabLabel, unreadTotal } from '@/lib/guardian';

export type GuardianTab = 'children' | 'feed' | 'me';

const TABS: { key: GuardianTab; label: string; path: string; icon: LucideIcon }[] = [
  { key: 'children', label: '자녀', path: '/guardian', icon: Baby },
  { key: 'feed', label: '알림', path: '/guardian/feed', icon: Bell },
  { key: 'me', label: '내 정보', path: '/guardian/me', icon: UserRound },
];

const SLOT = 'relative flex min-h-14 flex-col items-center justify-center gap-0.5 px-1 py-1.5 text-[11px] font-medium leading-tight';

/**
 * 보호자 화면 틀: 매장 메뉴(storeNav)와 섞지 않는 별도 레이아웃. 모바일은 하단 탭 3개(자녀 · 알림 · 내 정보),
 * 768px 이상은 제목 아래 탭 줄. 알림 탭 배지는 자녀별 안 읽음 합계 (unread를 넘기면 그 값, 아니면 직접 불러온다)
 */
export function GuardianShell({ current, title, eyebrow, description, action, unread, children }: {
  current: GuardianTab | null;
  title: ReactNode;
  eyebrow?: ReactNode;
  description?: ReactNode;
  action?: ReactNode;
  unread?: number;
  children: ReactNode;
}) {
  const [fetched, setFetched] = useState<number | null>(null);
  useEffect(() => {
    if (unread !== undefined) return;
    let ignore = false;
    getChildren().then((list) => !ignore && setFetched(unreadTotal(list))).catch(() => undefined);
    return () => {
      ignore = true;
    };
  }, [unread]);
  const count = unread ?? fetched ?? 0;

  // 숫자 배지는 장식(aria-hidden): 화면 읽기 프로그램은 탭 이름 "알림, 안 읽은 알림 N개"로 듣는다
  const badge = (key: GuardianTab) => key === 'feed' && count > 0 && (
    <span data-testid="unread-badge" aria-hidden="true"
      className="ml-1 inline-flex min-w-5 items-center justify-center rounded-full bg-violet-600 px-1.5 text-[11px] font-semibold text-white">
      {count > 99 ? '99+' : count}
    </span>
  );

  return (
    <AppShell header={<PageHeader eyebrow={eyebrow} title={title} description={description} action={action} />}
      tabs={(
        <nav aria-label="보호자 메뉴" className="hidden gap-4 border-b border-border text-sm md:flex print:hidden">
          {TABS.map((t) => (
            <Link key={t.key} to={t.path} aria-current={t.key === current ? 'page' : undefined} aria-label={t.key === 'feed' ? unreadTabLabel(t.label, count) : t.label}
              className={`flex items-center border-b-2 px-1 pb-2 font-medium ${t.key === current
                ? 'border-accent-strong text-foreground' : 'border-transparent text-muted-foreground hover:text-foreground'}`}>
              {t.label}{badge(t.key)}
            </Link>
          ))}
        </nav>
      )}>
      {children}
      <nav aria-label="보호자 하단 메뉴" data-bottom-nav
        className="fixed inset-x-0 bottom-0 z-40 border-t border-border bg-background/95 pb-[env(safe-area-inset-bottom)] backdrop-blur md:hidden print:hidden">
        <ul className="grid grid-cols-3">
          {TABS.map((t) => {
            const Icon = t.icon;
            return (
              <li key={t.key}>
                <Link to={t.path} aria-current={t.key === current ? 'page' : undefined} aria-label={t.key === 'feed' ? unreadTabLabel(t.label, count) : t.label}
                  className={`${SLOT} ${t.key === current ? 'text-accent-strong' : 'text-muted-foreground'}`}>
                  <Icon className="h-5 w-5" aria-hidden="true" />
                  <span className="flex items-center">{t.label}{badge(t.key)}</span>
                </Link>
              </li>
            );
          })}
        </ul>
      </nav>
    </AppShell>
  );
}
