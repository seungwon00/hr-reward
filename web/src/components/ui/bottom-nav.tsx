import { useState } from 'react';
import { Link } from 'react-router';
import {
  Briefcase, CalendarCheck, CalendarDays, Clock, Coins, Ellipsis, FileText, Gift, GraduationCap, House, School, Settings, Users,
  type LucideIcon,
} from 'lucide-react';
import { Sheet, SheetContent, SheetHeader, SheetTitle } from '@/components/ui/sheet';
import { bottomNav, type NavItem } from '@/lib/storeNav';

/** 메뉴 항목 아이콘 (메뉴 구성은 lib/storeNav 한 곳) */
const NAV_ICON: Record<NavItem['key'], LucideIcon> = {
  today: CalendarCheck,
  students: GraduationCap,
  classes: School,
  points: Coins,
  staff: Users,
  mine: Briefcase,
  manage: Settings,
  schedules: CalendarDays,
  attendance: Clock,
  payroll: FileText,
  coupons: Gift,
  work: Briefcase,
  'my-classes': School,
};

const COLS: Record<number, string> = { 1: 'grid-cols-1', 2: 'grid-cols-2', 3: 'grid-cols-3', 4: 'grid-cols-4', 5: 'grid-cols-5' };

const SLOT = 'flex min-h-14 flex-col items-center justify-center gap-0.5 px-1 py-1.5 text-[11px] font-medium leading-tight';

/**
 * 모바일 하단 탭 (설계 ui-refresh 2.3): 768px 미만에서만, 앞 4개 + 더보기 = 최대 5칸.
 * 태블릿(/kiosk)은 이 틀을 쓰지 않고, 인쇄에서는 숨긴다. AppShell이 data-bottom-nav를 보고 본문 아래 여백을 둔다
 */
export function BottomNav({ storeId, storeName, items }: { storeId: number; storeName: string; items: NavItem[] }) {
  const { tabs, more } = bottomNav(items);
  const [open, setOpen] = useState(false);
  const moreCurrent = more.some((i) => i.current);
  const href = (item: NavItem) => `/stores/${storeId}/${item.path}`;

  return (
    <nav aria-label={`${storeName} 하단 메뉴`} data-bottom-nav
      className="fixed inset-x-0 bottom-0 z-40 border-t border-border bg-background/95 pb-[env(safe-area-inset-bottom)] backdrop-blur md:hidden print:hidden">
      <ul className={`grid ${COLS[tabs.length + (more.length > 0 ? 1 : 0)]}`}>
        {tabs.map((item) => {
          const Icon = NAV_ICON[item.key];
          return (
            <li key={item.key}>
              <Link to={href(item)} aria-current={item.current ? 'page' : undefined}
                className={`${SLOT} ${item.current ? 'text-accent-strong' : 'text-muted-foreground'}`}>
                <Icon className="h-5 w-5" aria-hidden="true" />
                {item.label}
              </Link>
            </li>
          );
        })}
        {more.length > 0 && (
          <li>
            <button type="button" onClick={() => setOpen(true)} aria-haspopup="dialog"
              className={`${SLOT} w-full ${moreCurrent ? 'text-accent-strong' : 'text-muted-foreground'}`}>
              <Ellipsis className="h-5 w-5" aria-hidden="true" />
              더보기
            </button>
          </li>
        )}
      </ul>
      <Sheet open={open} onOpenChange={setOpen}>
        <SheetContent side="bottom" className="rounded-t-3xl pb-[calc(1rem+env(safe-area-inset-bottom))]">
          <SheetHeader>
            <SheetTitle>더보기</SheetTitle>
          </SheetHeader>
          <ul className="flex flex-col gap-1 px-3">
            {more.map((item) => {
              const Icon = NAV_ICON[item.key];
              return (
                <li key={item.key}>
                  <Link to={href(item)} onClick={() => setOpen(false)} aria-current={item.current ? 'page' : undefined}
                    className={`flex items-center gap-3 rounded-2xl px-4 py-3 text-base ${item.current ? 'bg-accent-soft font-semibold' : 'hover:bg-foreground/5'}`}>
                    <Icon className="h-5 w-5 text-muted-foreground" aria-hidden="true" />
                    {item.label}
                  </Link>
                </li>
              );
            })}
            <li>
              <Link to="/stores" onClick={() => setOpen(false)} className="flex items-center gap-3 rounded-2xl px-4 py-3 text-base hover:bg-foreground/5">
                <House className="h-5 w-5 text-muted-foreground" aria-hidden="true" />
                내 일터
              </Link>
            </li>
          </ul>
        </SheetContent>
      </Sheet>
    </nav>
  );
}
