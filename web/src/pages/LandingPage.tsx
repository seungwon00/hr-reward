import { Link, Navigate, useLocation, useSearchParams } from 'react-router';
import { ArrowRight, CalendarCheck, Gift, Sparkles, Wallet } from 'lucide-react';
import { isLoggedIn } from '@/api/auth';
import { HeroActions, HeroGlow, LandingArt, LandingFooter } from '@/components/landing/landing-blocks';
import { LandingHeader } from '@/components/landing/landing-header';
import { CHOOSER_NAV, LANDING_ART, landingRedirect } from '@/lib/landing';

// 처음 온 사람에게 보여 주는 첫 화면 (/). 짧은 소개 + "매장이에요 / 학원이에요" 고르기.
// 자세한 소개는 업종별 랜딩(/store, /academy). 예전 주소 /?for=academy는 /academy로 바꿔 준다 (설계 ui-refresh 7.1)

const CHOICES = [
  {
    to: '/store',
    title: '매장이에요',
    sub: '카페·음식점·편의점 같은 알바 매장',
    points: ['근무표와 주휴 대상 표시', '휴대폰 출퇴근과 지각·조퇴 판정', '급여·임금명세서와 보상 쿠폰'],
    art: LANDING_ART.counter,
  },
  {
    to: '/academy',
    title: '학원이에요',
    sub: '보습·예체능 학원과 공부방',
    points: ['입구 태블릿 출석(PIN)', '출석 포인트와 간식 쿠폰 교환', '반·시간표와 강사 근무·급여'],
    art: LANDING_ART.classroom,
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
        <section className="relative isolate overflow-hidden px-5 pt-28 pb-16 md:px-8 md:pt-36 md:pb-24">
          <HeroGlow />
          <div className="mx-auto flex max-w-6xl flex-col items-center gap-10">
            <div className="flex max-w-3xl flex-col items-center gap-5 text-center">
              <span className="flex items-center gap-1.5 rounded-full border border-violet-300/60 bg-background/60 px-3 py-1 text-xs font-medium text-violet-700 backdrop-blur">
                <Sparkles className="h-3.5 w-3.5" /> 알바 매장·학원을 위한 근태·보상 관리
              </span>
              <h1 className="text-4xl font-semibold leading-tight tracking-tight sm:text-6xl">
                일한 만큼,<br />
                <span className="bg-gradient-to-r from-violet-600 to-sky-500 bg-clip-text text-transparent">제대로 보상받는 일터</span>
              </h1>
              <p className="text-base text-muted-foreground sm:text-lg">어떤 곳에서 쓰시나요? 고르면 맞는 기능을 보여 드려요.</p>
            </div>

            <ul className="grid w-full gap-5 md:grid-cols-2">
              {CHOICES.map((c) => (
                <li key={c.to}>
                  <Link to={c.to} data-testid="industry-choice"
                    className="group flex h-full flex-col gap-5 rounded-3xl border border-border bg-background/80 p-6 shadow-xl shadow-violet-500/5 backdrop-blur transition-colors hover:border-violet-400/70 md:p-8">
                    <LandingArt {...c.art} eager className="w-full rounded-2xl" />
                    <div className="flex items-center justify-between gap-3">
                      <div className="flex flex-col gap-1">
                        <h2 className="text-2xl font-semibold md:text-3xl">{c.title}</h2>
                        <p className="text-sm text-muted-foreground">{c.sub}</p>
                      </div>
                      <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-violet-600 text-white transition-transform group-hover:translate-x-1">
                        <ArrowRight className="h-5 w-5" aria-hidden="true" />
                      </span>
                    </div>
                    <ul className="flex flex-col gap-1.5 text-sm text-muted-foreground">
                      {c.points.map((p) => <li key={p}>· {p}</li>)}
                    </ul>
                  </Link>
                </li>
              ))}
            </ul>

            <div className="flex flex-col items-center gap-3">
              <HeroActions loggedIn={loggedIn} />
              <p className="text-sm text-muted-foreground">베타 기간 무료 · 카드 등록 필요 없음</p>
            </div>
          </div>
        </section>

        <section className="px-5 pb-20 md:px-8">
          <ul className="mx-auto grid max-w-6xl gap-4 md:grid-cols-3">
            {STRENGTHS.map((s) => (
              <li key={s.title} className="flex flex-col gap-3 rounded-3xl border border-border p-6">
                <span className="flex h-10 w-10 items-center justify-center rounded-2xl bg-violet-500/10 text-violet-600">
                  <s.icon className="h-5 w-5" />
                </span>
                <h3 className="text-lg font-semibold">{s.title}</h3>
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
