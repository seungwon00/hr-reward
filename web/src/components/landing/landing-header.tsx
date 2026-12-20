import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router';
import { ArrowUpRight, Menu } from 'lucide-react';
import { BrandLogo } from '@/components/ui/brand-logo';
import { Sheet, SheetContent, SheetDescription, SheetTitle, SheetTrigger } from '@/components/ui/sheet';
import { type LandingNavItem, scrollToSection, startCta } from '@/lib/landing';

/**
 * 랜딩 상단 메뉴: 로고 / 알약 모양 메뉴(섹션 스크롤 또는 다른 랜딩 주소) / 로그인 + 시작 버튼.
 * 늘 위에 고정되고, 스크롤을 내리면 반투명 배경이 생긴다. 모바일은 햄버거 → 오른쪽 시트
 */
export function LandingHeader({ loggedIn, nav }: { loggedIn: boolean; nav: LandingNavItem[] }) {
  const [scrolled, setScrolled] = useState(false);
  const [menuOpen, setMenuOpen] = useState(false);
  // 시트가 닫힌 뒤(스크롤 잠금이 풀린 뒤) 이동할 섹션
  const pendingSection = useRef<string | null>(null);
  const cta = startCta(loggedIn);

  useEffect(() => {
    const onScroll = () => setScrolled(window.scrollY > 8);
    onScroll();
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => window.removeEventListener('scroll', onScroll);
  }, []);

  const goTo = (e: React.MouseEvent, id: string) => {
    e.preventDefault();
    scrollToSection(id);
  };

  return (
    <header className={`fixed inset-x-0 top-0 z-40 transition-colors duration-300 ${
      scrolled ? 'border-b border-border bg-background/80 backdrop-blur-md' : 'border-b border-transparent'
    }`}>
      <div className="mx-auto flex h-16 max-w-6xl items-center justify-between gap-4 px-5 md:h-20 md:px-8">
        <BrandLogo />

        <nav aria-label="랜딩 메뉴" className="hidden md:block">
          <ul className="flex items-center gap-1 rounded-full border border-border bg-background/60 p-1 backdrop-blur">
            {nav.map((item) => (
              <li key={item.label}>
                {item.section ? (
                  <a href={`#${item.section}`} onClick={(e) => goTo(e, item.section!)} className={PILL}>{item.label}</a>
                ) : <Link to={item.to!} className={PILL}>{item.label}</Link>}
              </li>
            ))}
          </ul>
        </nav>

        <div className="hidden items-center gap-4 md:flex">
          {!loggedIn && <Link to="/login" className="text-sm font-medium hover:text-violet-600">로그인</Link>}
          <StartButton {...cta} />
        </div>

        <Sheet open={menuOpen} onOpenChange={setMenuOpen}>
          <SheetTrigger asChild>
            <button type="button" aria-label="메뉴 열기" className="rounded-xl p-2 hover:bg-foreground/5 md:hidden">
              <Menu className="h-5 w-5" />
            </button>
          </SheetTrigger>
          <SheetContent side="right" className="w-72 p-6"
            onCloseAutoFocus={(e) => {
              const id = pendingSection.current;
              if (!id) return;
              // 메뉴 버튼으로 포커스를 돌리면 화면이 맨 위로 튈 수 있어서, 대신 고른 섹션으로 이동한다
              e.preventDefault();
              pendingSection.current = null;
              scrollToSection(id);
            }}>
            <SheetTitle className="sr-only">메뉴</SheetTitle>
            <SheetDescription className="sr-only">이동할 곳을 고르세요</SheetDescription>
            <BrandLogo />
            <nav aria-label="랜딩 메뉴" className="mt-4">
              <ul className="flex flex-col gap-1">
                {nav.map((item) => (
                  <li key={item.label}>
                    {item.section ? (
                      <a href={`#${item.section}`} className={SHEET_ITEM}
                        onClick={(e) => {
                          e.preventDefault();
                          pendingSection.current = item.section!;
                          setMenuOpen(false);
                        }}>
                        {item.label}
                      </a>
                    ) : <Link to={item.to!} className={SHEET_ITEM} onClick={() => setMenuOpen(false)}>{item.label}</Link>}
                  </li>
                ))}
              </ul>
            </nav>
            <div className="mt-auto flex flex-col gap-3">
              {!loggedIn && (
                <Link to="/login" className="rounded-2xl border border-border px-4 py-3 text-center text-sm font-medium hover:bg-foreground/5">
                  로그인
                </Link>
              )}
              <StartButton {...cta} className="justify-center" />
            </div>
          </SheetContent>
        </Sheet>
      </div>
    </header>
  );
}

const PILL = 'block rounded-full px-4 py-1.5 text-sm font-medium text-muted-foreground transition-colors hover:bg-foreground/5 hover:text-foreground';
const SHEET_ITEM = 'block rounded-2xl px-3 py-3 text-base font-medium hover:bg-foreground/5';

/** "무료로 시작하기 ↗" / "내 일터로 ↗" */
const START_BUTTON_STYLE = {
  primary: 'bg-primary text-primary-foreground hover:bg-primary/90',
  outline: 'border border-border bg-background hover:bg-foreground/5',
  gradient: 'bg-gradient-to-r from-violet-600 to-sky-500 text-white hover:opacity-90',
};

export const StartButton = ({ label, to, variant = 'primary', className = '' }: {
  label: string;
  to: string;
  variant?: keyof typeof START_BUTTON_STYLE;
  className?: string;
}) => (
  <Link to={to}
    className={`inline-flex items-center gap-1.5 rounded-2xl px-5 py-2.5 text-sm font-medium transition-colors ${START_BUTTON_STYLE[variant]} ${className}`}>
    {label} <ArrowUpRight className="h-4 w-4" />
  </Link>
);
