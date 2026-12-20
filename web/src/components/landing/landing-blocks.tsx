import { useLayoutEffect, useRef, useState } from 'react';
import { Link } from 'react-router';
import { ArrowUpRight, Check, Clock, type LucideIcon } from 'lucide-react';
import { StartButton } from '@/components/landing/landing-header';
import { Reveal } from '@/components/landing/reveal';
import { Accordion, AccordionContent, AccordionItem, AccordionTrigger } from '@/components/ui/accordion';
import { BrandLogo } from '@/components/ui/brand-logo';
import { type LandingNavItem, scrollToSection, startCta } from '@/lib/landing';
import { josa, type OrgTerms } from '@/lib/orgTerms';
import { useOrgTerms } from '@/lib/useOrgTerms';

// 랜딩 페이지(/, /store, /academy) 공통 조각. 업종별 내용은 각 페이지가 넘긴다.
// 시각 규칙: 중립색(흰색·검정·회색) 위주, 강조색(보라, --accent-strong)은 버튼·링크·핵심 숫자에만.
// 그라데이션·흐린 색 덩어리·그림자 카드 없이 얇은 선(border)과 넉넉한 여백으로 나눈다

const COPYRIGHT_YEAR = new Date().getFullYear();

/** 로그인 상태면 "내 일터로"를 크게, 아니면 시작하기 + 로그인 */
export function HeroActions({ loggedIn }: { loggedIn: boolean }) {
  const cta = startCta(loggedIn);
  if (loggedIn) {
    return (
      <div className="flex flex-wrap items-center gap-3">
        <StartButton {...cta} className="px-8 py-4 text-lg" />
      </div>
    );
  }
  return (
    <div className="flex flex-wrap items-center gap-3">
      <StartButton {...cta} className="px-6 py-3 text-base" />
      <Link to="/login" className="rounded-xl border border-border px-6 py-3 text-base font-medium transition-colors hover:bg-foreground/5">
        로그인
      </Link>
    </div>
  );
}

/** 첫 화면 제목: 가는 글씨 + 굵은 글씨의 대비, 자간 살짝 좁게 */
export function HeroTitle({ light, strong }: { light: string; strong: string }) {
  return (
    <h1 className="text-4xl leading-[1.15] tracking-tight sm:text-5xl lg:text-6xl">
      <span className="block font-light text-muted-foreground">{light}</span>
      <span className="block font-bold">{strong}</span>
    </h1>
  );
}

export interface Pain { icon: LucideIcon; title: string; body: string }

export function PainSection({ pains }: { pains: Pain[] }) {
  const terms = useOrgTerms();
  return (
    <Section eyebrow="이런 고민 있으신가요?" title={`${terms.owner}의 고민 ${pains.length}가지`}>
      <div className="grid gap-4 md:grid-cols-3">
        {pains.map((p, i) => (
          <Reveal key={p.title} delay={i * 100} className="h-full">
            <div className="flex h-full flex-col gap-3 rounded-xl border border-border p-6">
              <p.icon className="h-5 w-5 text-muted-foreground" strokeWidth={1.5} aria-hidden="true" />
              <h3 className="text-lg font-semibold tracking-tight">{p.title}</h3>
              <p className="text-muted-foreground">{p.body}</p>
            </div>
          </Reveal>
        ))}
      </div>
    </Section>
  );
}

export interface Feature {
  title: string;
  body: string;
  points: string[];
  /** 예시 화면 (components/landing/demos) */
  demo: React.ReactNode;
}

/** 기능 한 줄: 번호 "01" + 제목·설명·체크리스트(왼쪽 정렬) + 예시 화면. 줄마다 좌우를 바꾼다 */
export function FeatureSection({ id, eyebrow, title, features, start = 1 }: {
  id?: string;
  eyebrow: string;
  title: string;
  features: Feature[];
  /** 번호 시작 (직원 화면 소개처럼 이어지는 섹션) */
  start?: number;
}) {
  return (
    <Section id={id} eyebrow={eyebrow} title={title}>
      <div className="flex flex-col gap-20 md:gap-28">
        {features.map((f, i) => (
          <Reveal key={f.title}>
            <div className="grid items-center gap-10 md:grid-cols-2 md:gap-16" data-testid="feature">
              <div className={`flex flex-col gap-4 ${i % 2 === 1 ? 'md:order-2' : ''}`}>
                <span className="font-mono text-sm text-muted-foreground">{String(start + i).padStart(2, '0')}</span>
                <h3 className="text-2xl font-semibold tracking-tight md:text-3xl">{f.title}</h3>
                <p className="text-muted-foreground md:text-lg">{f.body}</p>
                <ul className="flex flex-col gap-2 border-t border-border pt-4">
                  {f.points.map((point) => (
                    <li key={point} className="flex items-start gap-2 text-sm">
                      <Check className="mt-0.5 h-4 w-4 shrink-0 text-muted-foreground" aria-hidden="true" /> {point}
                    </li>
                  ))}
                </ul>
              </div>
              <div className="flex min-w-0 flex-wrap items-start justify-center gap-6">{f.demo}</div>
            </div>
          </Reveal>
        ))}
      </div>
    </Section>
  );
}

/** 아직 없는 기능: 점선 카드 + "준비 중" (있는 것처럼 쓰지 않는다) */
export function ComingSoonSection({ items }: { items: Pain[] }) {
  return (
    <Section eyebrow="준비 중" title="이런 기능도 준비하고 있어요" description="아직 쓸 수 없는 기능이에요. 나오면 알려 드릴게요.">
      <ul className="grid gap-4 md:grid-cols-3" data-testid="coming-soon">
        {items.map((u, i) => (
          <li key={u.title}>
            <Reveal delay={i * 100} className="h-full">
              <div className="flex h-full flex-col gap-3 rounded-xl border border-dashed border-border p-6">
                <span className="flex items-center justify-between gap-2">
                  <u.icon className="h-5 w-5 text-muted-foreground" strokeWidth={1.5} aria-hidden="true" />
                  <span className="rounded-md border border-border px-1.5 py-0.5 text-xs text-muted-foreground">준비 중</span>
                </span>
                <h3 className="text-lg font-semibold tracking-tight">{u.title}</h3>
                <p className="text-muted-foreground">{u.body}</p>
              </div>
            </Reveal>
          </li>
        ))}
      </ul>
    </Section>
  );
}

// 정식 출시 후 요금(안). 결제 기능은 없고 모든 버튼은 시작하기(회원가입)로 간다.
// label의 **굵게**는 강조, soon은 아직 없는 기능(회색 "준비 중" 배지)
type PlanFeature = { label: string; soon?: boolean };

const freeFeatures = (t: OrgTerms): PlanFeature[] => [
  { label: `${t.member} **5명**까지` },
  { label: '근무표 · 주휴 대상 자동 표시' },
  { label: '출퇴근 기록 · 지각·조퇴 자동 판정' },
  { label: '월 근태 마감' },
  { label: '보상 규칙 **1개**' },
  { label: `쿠폰 지급 · ${t.member} 쿠폰함` },
  { label: '근태 기록 최근 **3개월** 보기' },
];

// 무료와 다른 부분은 **강조**
const proFeatures = (t: OrgTerms): PlanFeature[] => [
  { label: `${t.member} 수 **무제한**` },
  { label: '근무표 · 주휴 대상 자동 표시' },
  { label: '출퇴근 기록 · 지각·조퇴 자동 판정' },
  { label: '월 근태 마감' },
  { label: '보상 규칙 **무제한** (개근 + 누적 근무 함께)' },
  { label: `쿠폰 지급 · ${t.member} 쿠폰함` },
  { label: '근태 기록 **기간 제한 없이** 보기' },
  { label: `**${t.manager} 권한** 지정` },
  { label: `**${t.org} 여러 개** 관리` },
  { label: '출퇴근 수정 요청·승인' },
  // 위치 출근 인증은 알바 매장 기능 (학원 강사 출근에는 계획 없음)
  ...(t.type === 'STORE' ? [{ label: `${t.org} 출근 인증`, soon: true }] : []),
  { label: '근태 엑셀 내보내기', soon: true },
];


/** 요금: 무료 | 프로 월간 | 프로 연간. 1280px 이상 3열, 좁으면 세로로 쌓고 프로 연간 → 프로 월간 → 무료 순서 */
export function PricingSection({ loggedIn, note }: { loggedIn: boolean; note?: string }) {
  const terms = useOrgTerms();
  const cta = startCta(loggedIn);
  // 요금 카드 버튼: 로그인 전에는 카드별 문구로 회원가입, 로그인 후에는 "내 일터로"
  const planCta = (label: string) => (loggedIn ? cta : { label, to: cta.to });
  return (
    <Section id="pricing" eyebrow="요금" title="베타 기간에는 모든 기능이 무료예요"
      description="정식 출시 후 적용될 요금이에요." tinted>
      <div className="grid w-full max-w-md items-stretch gap-5 xl:max-w-none xl:grid-cols-3">
        <Reveal className="order-3 h-full xl:order-1">
          <PlanCard name="무료" tagline={`작은 ${terms.org}에서 시작하기 좋아요`} price="0원" features={freeFeatures(terms)}
            button={<StartButton {...planCta('무료로 시작하기')} variant="outline" className="justify-center py-3" />}
            buttonNote="카드 등록 필요 없음" />
        </Reveal>
        <Reveal delay={100} className="order-2 h-full">
          <PlanCard name="프로 월간" tagline="부담 없이 한 달씩" price="9,900원" period="/ 월" note={`${terms.org}당`}
            subnote="언제든 해지 가능" features={proFeatures(terms)}
            button={<StartButton {...planCta('프로 시작하기')} variant="outline" className="justify-center py-3" />}
            buttonNote="베타 기간에는 무료예요" />
        </Reveal>
        <Reveal delay={200} className="order-1 h-full xl:order-3">
          <PlanCard name="프로 연간" tagline={`${josa(terms.member, '이')} 늘어도 보상까지 자동으로`} recommended featured
            price="99,000원" period="/ 년" priceBadge="2개월 무료" note={`${terms.org}당 · 월 8,250원꼴`}
            features={proFeatures(terms)}
            button={<StartButton {...planCta('프로 연간으로 시작하기')} className="justify-center py-3" />}
            buttonNote="베타 기간에는 무료예요" />
        </Reveal>
      </div>
      {note && <p className="text-sm text-muted-foreground">{note}</p>}
    </Section>
  );
}

export function FaqSection({ faqs }: { faqs: { q: string; a: string }[] }) {
  return (
    <Section id="faq" eyebrow="FAQ" title="자주 묻는 질문">
      <Reveal className="w-full max-w-3xl">
        <Accordion type="single" collapsible className="rounded-xl border border-border px-6 md:px-8">
          {faqs.map((f, i) => (
            <AccordionItem key={f.q} value={`faq-${i}`}>
              <AccordionTrigger className="py-6 text-base hover:no-underline md:text-lg">{f.q}</AccordionTrigger>
              <AccordionContent className="pb-6 text-muted-foreground md:text-base">{f.a}</AccordionContent>
            </AccordionItem>
          ))}
        </Accordion>
      </Reveal>
    </Section>
  );
}

/** 마지막 행동 유도: 얇은 선 상자 안 왼쪽 정렬 */
export function FinalCta({ loggedIn, title, body }: { loggedIn: boolean; title: React.ReactNode; body: string }) {
  const cta = startCta(loggedIn);
  return (
    <section className="px-5 pb-24 md:px-8 md:pb-32">
      <Reveal className="mx-auto max-w-6xl">
        <div className="flex flex-col items-start gap-5 rounded-xl border border-border px-6 py-12 md:px-12 md:py-16">
          <h2 className="text-3xl font-semibold leading-tight tracking-tight md:text-4xl">{title}</h2>
          <p className="text-muted-foreground">{body}</p>
          <Link to={cta.to}
            className="inline-flex items-center gap-1.5 rounded-xl bg-accent-strong px-6 py-3 font-medium text-accent-strong-foreground transition-opacity hover:opacity-90">
            {cta.label} <ArrowUpRight className="h-4 w-4" aria-hidden="true" />
          </Link>
        </div>
      </Reveal>
    </section>
  );
}

export function LandingFooter({ loggedIn, nav }: { loggedIn: boolean; nav: LandingNavItem[] }) {
  return (
    <footer className="border-t border-border">
      <div className="mx-auto flex max-w-6xl flex-col gap-6 px-5 py-10 md:flex-row md:items-center md:justify-between md:px-8">
        <div className="flex flex-col gap-2">
          <BrandLogo plain />
          <p className="text-sm text-muted-foreground">일한 만큼, 제대로 보상받는 일터</p>
        </div>
        <nav aria-label="바닥글 메뉴">
          <ul className="flex flex-wrap gap-x-5 gap-y-2 text-sm text-muted-foreground">
            {nav.map((item) => (
              <li key={item.label}>
                {item.section ? (
                  <a href={`#${item.section}`} onClick={(e) => { e.preventDefault(); scrollToSection(item.section!); }} className="hover:text-foreground">
                    {item.label}
                  </a>
                ) : <Link to={item.to!} className="hover:text-foreground">{item.label}</Link>}
              </li>
            ))}
            <li><Link to="/store" className="hover:text-foreground">알바 매장용</Link></li>
            <li><Link to="/academy" className="hover:text-foreground">학원용</Link></li>
            {!loggedIn && <li><Link to="/login" className="hover:text-foreground">로그인</Link></li>}
          </ul>
        </nav>
      </div>
      <p className="mx-auto max-w-6xl px-5 pb-8 text-xs text-muted-foreground md:px-8">© {COPYRIGHT_YEAR} HR Reward</p>
    </footer>
  );
}

function PlanCard({
  name, tagline, price, period, priceBadge, note, subnote, recommended = false, featured = false,
  features, button, buttonNote,
}: {
  name: string;
  tagline: string;
  price: string;
  period?: string;
  /** 가격 옆 작은 표시 ("2개월 무료") */
  priceBadge?: string;
  note?: string;
  /** 가격 아래 더 작은 안내 ("언제든 해지 가능") */
  subnote?: string;
  recommended?: boolean;
  /** 가장 강조하는 카드: 진한 선 */
  featured?: boolean;
  features: PlanFeature[];
  button: React.ReactNode;
  /** 버튼 아래 작은 안내 ("카드 등록 필요 없음") */
  buttonNote: string;
}) {
  return (
    <div className={`flex h-full flex-col gap-6 rounded-xl border bg-background p-7 md:p-8 ${featured ? 'border-foreground' : 'border-border'}`}>
      <div className="flex flex-col gap-1">
        <div className="flex items-center justify-between gap-2">
          <h3 className="text-xl font-semibold tracking-tight">{name}</h3>
          {recommended && <span className="rounded-md bg-foreground px-2 py-0.5 text-xs font-medium text-background">추천</span>}
        </div>
        <p className="text-sm text-muted-foreground">{tagline}</p>
      </div>
      <div className="flex flex-col gap-1">
        <p className="flex flex-wrap items-baseline gap-x-1.5">
          <span className="text-4xl font-semibold tracking-tight tabular-nums">{price}</span>
          {period && <span className="text-muted-foreground">{period}</span>}
          {priceBadge && <span className="ml-1 self-center text-xs font-medium text-accent-strong">{priceBadge}</span>}
        </p>
        {/* 비어 있어도 같은 높이를 차지해 세 카드의 목록 시작 위치를 맞춘다 */}
        <p className="min-h-5 text-sm text-muted-foreground">{note}</p>
        <p className="min-h-4 text-xs text-muted-foreground">{subnote}</p>
      </div>
      <ul className="flex flex-col gap-2.5 border-t border-border pt-5">
        {features.map((f) => (
          <li key={f.label} className={`flex items-start gap-2 text-sm ${f.soon ? 'text-muted-foreground' : ''}`}>
            {f.soon
              ? <Clock className="mt-0.5 h-4 w-4 shrink-0 text-muted-foreground" aria-hidden="true" />
              : <Check className="mt-0.5 h-4 w-4 shrink-0 text-muted-foreground" aria-hidden="true" />}
            <span>
              {f.label.split(/\*\*(.+?)\*\*/).map((part, i) => (i % 2 === 1 ? <strong key={i} className="font-semibold">{part}</strong> : part))}
              {f.soon && (
                <span className="ml-1.5 whitespace-nowrap rounded-md border border-border px-1.5 py-0.5 text-[11px] text-muted-foreground">준비 중</span>
              )}
            </span>
          </li>
        ))}
      </ul>
      {/* mt-auto: 버튼과 안내를 카드 맨 아래로 내려 세 카드의 높이를 맞춘다 */}
      <div className="mt-auto flex flex-col gap-2">
        {button}
        <p className="text-center text-xs text-muted-foreground">{buttonNote}</p>
      </div>
    </div>
  );
}

export function Section({ id, eyebrow, title, description, tinted = false, children }: {
  id?: string;
  eyebrow: string;
  title: string;
  description?: string;
  /** 섹션 구분용 옅은 배경 */
  tinted?: boolean;
  children: React.ReactNode;
}) {
  return (
    // scroll-mt: 고정 헤더에 제목이 가려지지 않게
    <section id={id} className={`scroll-mt-20 px-5 py-24 md:scroll-mt-24 md:px-8 md:py-32 ${tinted ? 'border-y border-border bg-foreground/[0.02]' : ''}`}>
      <div className="mx-auto flex max-w-6xl flex-col gap-14">
        <Reveal className="flex max-w-2xl flex-col gap-3">
          <p className="text-sm font-medium text-muted-foreground">{eyebrow}</p>
          <h2 className="text-3xl font-semibold tracking-tight md:text-4xl">{title}</h2>
          {description && <p className="text-muted-foreground md:text-lg">{description}</p>}
        </Reveal>
        {children}
      </div>
    </section>
  );
}

/** 띠가 흐르는 속도(px/s). 화면 너비와 상관없이 같은 속도로 읽히게 한다 */
const MARQUEE_PX_PER_SECOND = 15;

/**
 * 기능 키워드가 흘러가는 띠.
 * - 단위: "• 근무표 • 출퇴근 • … • 개근 보상" 6개. 점 뒤·키워드 뒤의 오른쪽 padding으로 간격을 만들어서
 *   세트 안(점→키워드)과 세트 사이(키워드→다음 점) 간격이 이음새를 포함해 어디서나 같다. 마지막 "개근 보상" 뒤에는 빈 칸(index.css --marquee-unit-gap)을 둬서
 *   다음 단위의 "• 근무표"가 나오기 전에 한 박자 쉰다.
 * - 줄: 단위를 화면 너비 이상이 될 때까지 반복한다. 단위를 늘이거나(min-width·justify) gap을 쓰지 않아서
 *   이음새에도 빈 공간이 생기지 않는다.
 * - 같은 줄 두 개를 이어 붙이고 트랙을 -50%(줄 하나)만큼 흘린 뒤 처음으로 돌아가 끊김 없이 반복한다.
 *   줄 길이로 시간을 정해 속도를 일정하게 하고, 글꼴이 늦게 로드되거나 화면 크기가 바뀌면 다시 잰다.
 * - 넓은 화면에서는 마스크로 오른쪽 약 1/4을 가려서 글자가 약 70% 지점에서 서서히 나타난다.
 *   가린 구간에도 글자는 실제로 흐르고 있다.
 * - 화면 읽기 프로그램에는 키워드를 한 번만 읽히고, 흘러가는 띠는 장식으로 뺀다
 */
export function KeywordBand({ keywords }: { keywords: string[] }) {
  const bandRef = useRef<HTMLDivElement>(null);
  const unitRef = useRef<HTMLDivElement>(null);
  const [layout, setLayout] = useState({ repeat: 1, unitWidth: 0 });

  // 그리기 전에 재서 반복 횟수가 1에서 바뀌는 순간이 보이지 않게 한다
  useLayoutEffect(() => {
    const band = bandRef.current;
    const unit = unitRef.current;
    if (!band || !unit) return;
    const update = () => {
      const unitWidth = unit.getBoundingClientRect().width;
      if (unitWidth === 0) return;
      // 줄 하나가 화면보다 길어야 -50%까지 흐르는 동안 오른쪽 끝이 비지 않는다
      const repeat = Math.max(1, Math.ceil(Math.max(band.clientWidth, window.innerWidth) / unitWidth));
      setLayout((prev) => (prev.repeat === repeat && Math.abs(prev.unitWidth - unitWidth) < 1 ? prev : { repeat, unitWidth }));
    };
    update();
    const observer = new ResizeObserver(update);
    observer.observe(band);
    observer.observe(unit);
    return () => observer.disconnect();
  }, []);

  const lane = (copy: boolean) => (
    <div className={`marquee-lane flex shrink-0 ${copy ? 'marquee-copy' : ''}`}>
      {Array.from({ length: layout.repeat }, (_, r) => (
        <div key={r} ref={!copy && r === 0 ? unitRef : undefined}
          className={`marquee-unit flex shrink-0 items-center ${r > 0 ? 'marquee-repeat' : ''}`}>
          {/* 점을 뒤의 키워드와 묶어 두면 줄바꿈(움직임 줄이기)할 때 "• 근무표"처럼 함께 넘어간다.
              묶음 자체에는 여백이 없고 간격은 키워드·점의 padding이 만든다 */}
          {keywords.map((k) => (
            <span key={k} className="flex shrink-0 items-center">
              <span className="marquee-sep flex items-center">
                <span className="h-1 w-1 rounded-full bg-foreground/25" />
              </span>
              <span className="marquee-word whitespace-nowrap text-base font-medium text-muted-foreground md:text-lg">{k}</span>
            </span>
          ))}
          {/* 마지막 "개근 보상" 뒤에는 빈 칸을 둬서 다음 단위가 나오기 전에 한 박자 쉰다 */}
          <span className="marquee-sep marquee-unit-end invisible flex items-center"><span /></span>
        </div>
      ))}
    </div>
  );

  const duration = layout.unitWidth > 0 ? (layout.repeat * layout.unitWidth) / MARQUEE_PX_PER_SECOND : undefined;
  return (
    <div ref={bandRef} className="marquee overflow-hidden border-y border-border py-5">
      <ul className="sr-only" aria-label="주요 기능">
        {keywords.map((k) => <li key={k}>{k}</li>)}
      </ul>
      {/* 흐림 마스크는 위아래 테두리선까지 지우지 않게 안쪽에 씌운다 (index.css .marquee-mask) */}
      <div className="marquee-mask overflow-hidden">
        <div aria-hidden className="marquee-track flex w-max"
          style={duration ? { animationDuration: `${duration}s` } : undefined}>
          {lane(false)}
          {lane(true)}
        </div>
      </div>
    </div>
  );
}
