import { Link, Navigate, useLocation, useSearchParams } from 'react-router';
import { ArrowRight, CalendarCheck, Gift, Wallet } from 'lucide-react';
import { isLoggedIn } from '@/api/auth';
import { AcademyKioskDemo, AcademyTodayDemo, StoreScheduleDemo, StoreTodayDemo } from '@/components/landing/demos';
import { HeroActions, HeroTitle, LandingFooter } from '@/components/landing/landing-blocks';
import { LandingHeader } from '@/components/landing/landing-header';
import { CHOOSER_NAV, landingRedirect } from '@/lib/landing';

// 처음 온 사람에게 보여 주는 첫 화면 (/). 짧은 소개 + "매장이에요 / 학원이에요" 고르기.
// 카드에는 그 업종의 실제 화면 조각(예시 화면)을 둔다. 자세한 소개는 업종별 랜딩(/store, /academy).
// 예전 주소 /?for=academy는 /academy로 바꿔 준다 (설계 ui-refresh 7.1)

const CHOICES = [
  {
    to: '/store',
    title: '매장이에요',
    sub: '카페·음식점·편의점 같은 알바 매장',
    points: ['근무표와 주휴 대상 표시', '휴대폰 출퇴근과 지각·조퇴 판정', '급여·임금명세서와 보상 쿠폰'],
    demos: [<StoreScheduleDemo key="schedule" eager />, <StoreTodayDemo key="today" eager />],
  },
  {
    to: '/academy',
    title: '학원이에요',
    sub: '보습·예체능 학원과 공부방',
    points: ['입구 태블릿 출석(PIN)', '출석 포인트와 간식 쿠폰 교환', '반·시간표와 강사 근무·급여'],
    demos: [<AcademyKioskDemo key="kiosk" eager />, <AcademyTodayDemo key="today" eager />],
  },
];

const STRENGTHS = [
  { icon: CalendarCheck, title: '기록은 자동으로', body: '출퇴근·출석을 누르면 지각·주휴 대상이 저절로 판정돼요.' },
  { icon: Gift, title: '성실함에는 보상을', body: '정해 둔 규칙으로 쿠폰과 포인트를 줘요. 직원은 쿠폰함에서, 학생은 입구 태블릿에서 바로 확인해요.' },
  { icon: Wallet, title: '월말 정리는 한 번에', body: '한 달을 마감하면 근태가 확정되고 급여와 명세서가 만들어져요.' },
];

export default function LandingPage() {
  const [searchParams] = useSearchParams();
  const { hash } = useLocation();
  const loggedIn = isLoggedIn();
  const redirect = landingRedirect(searchParams.get('for'));
  if (redirect) return <Navigate to={{ pathname: redirect, hash }} replace />;

  return (
    <div className="min-h-[100dvh] overflow-x-clip font-geist">
      <LandingHeader loggedIn={loggedIn} nav={CHOOSER_NAV} />
      <main>
        <section className="px-5 pt-28 pb-24 md:px-8 md:pt-36 md:pb-32">
          <div className="mx-auto flex max-w-6xl flex-col gap-14">
            <div className="flex max-w-3xl flex-col items-start gap-6">
              <p className="text-sm font-medium text-muted-foreground">알바 매장·학원을 위한 근태·보상 관리</p>
              <HeroTitle light="일한 만큼," strong="제대로 보상받는 일터" />
              <p className="text-base text-muted-foreground sm:text-lg">어떤 곳에서 쓰시나요? 고르면 맞는 기능을 보여 드려요.</p>
              <HeroActions loggedIn={loggedIn} />
              <p className="text-sm text-muted-foreground">베타 기간 무료 · 카드 등록 필요 없음</p>
            </div>

            <ul className="grid gap-5 md:grid-cols-2">
              {CHOICES.map((c) => (
                <li key={c.to} className="relative flex flex-col gap-6 rounded-xl border border-border p-6 transition-colors hover:border-foreground/40 md:p-8">
                  {/* 화면 조각: 넓으면 둘을 나란히, 좁으면 첫 화면만 */}
                  <div className="grid grid-cols-1 items-end gap-4 sm:grid-cols-[1.7fr_1fr]">
                    {c.demos[0]}
                    <div className="hidden min-w-0 sm:block">{c.demos[1]}</div>
                  </div>
                  <div className="flex items-end justify-between gap-3 border-t border-border pt-5">
                    <div className="flex flex-col gap-1">
                      {/* 카드 전체를 누를 수 있게 링크를 늘린다 (after:absolute) */}
                      <h2 className="text-2xl font-semibold tracking-tight md:text-3xl">
                        <Link to={c.to} data-testid="industry-choice" className="after:absolute after:inset-0 after:content-['']">{c.title}</Link>
                      </h2>
                      <p className="text-sm text-muted-foreground">{c.sub}</p>
                    </div>
                    <ArrowRight className="h-6 w-6 shrink-0 text-accent-strong" aria-hidden="true" />
                  </div>
                  <ul className="flex flex-col gap-1.5 text-sm text-muted-foreground">
                    {c.points.map((p) => <li key={p}>{p}</li>)}
                  </ul>
                </li>
              ))}
            </ul>
          </div>
        </section>

        <section className="border-t border-border px-5 py-24 md:px-8 md:py-32">
          <ul className="mx-auto grid max-w-6xl gap-10 md:grid-cols-3">
            {STRENGTHS.map((s, i) => (
              <li key={s.title} className="flex flex-col gap-3">
                <span className="flex items-center gap-2 font-mono text-sm text-muted-foreground">
                  {String(i + 1).padStart(2, '0')} <s.icon className="h-4 w-4" strokeWidth={1.5} aria-hidden="true" />
                </span>
                <h3 className="text-lg font-semibold tracking-tight">{s.title}</h3>
                <p className="text-muted-foreground">{s.body}</p>
              </li>
            ))}
          </ul>
        </section>
      </main>
      <LandingFooter loggedIn={loggedIn} nav={[]} />
    </div>
  );
}
