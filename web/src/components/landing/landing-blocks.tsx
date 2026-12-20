import { Link } from 'react-router';
import { ArrowUpRight, Check, Clock, type LucideIcon } from 'lucide-react';
import { DemoZoom } from '@/components/landing/demos';
import { StartButton } from '@/components/landing/landing-header';
import { Reveal } from '@/components/landing/reveal';
import { Accordion, AccordionContent, AccordionItem, AccordionTrigger } from '@/components/ui/accordion';
import { BrandLogo } from '@/components/ui/brand-logo';
import { type LandingNavItem, scrollToSection, startCta, type Tone } from '@/lib/landing';
import { josa, type OrgTerms } from '@/lib/orgTerms';
import { useOrgTerms } from '@/lib/useOrgTerms';

// 랜딩 페이지(/, /store, /academy) 공통 조각. 업종별 내용은 각 페이지가 넘긴다.
// 시각 규칙: 평평한 단색 팔레트(보라 메인 + 하늘·민트·노랑, index.css --pal-*), 핵심 숫자·버튼은 보라.
// 그라데이션·흐린 색 덩어리·반짝이 배지·사람 그림 없이 얇은 선(border)과 넉넉한 여백으로 나눈다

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

export interface Pain { title: string; body: string; icon?: LucideIcon }

/** 큰 번호(옅은 회색) — 고민·기능·단계 앞에 쓴다 */
const BigNumber = ({ n, className = '' }: { n: number; className?: string }) => (
  <span aria-hidden="true" className={`font-bold leading-none tabular-nums tracking-tight text-accent-strong/25 ${className}`}>
    {String(n).padStart(2, '0')}
  </span>
);

/** 고민 3가지: 큰 번호 + 굵은 한 줄 + 설명, 3단 (모바일은 세로) */
export function PainSection({ pains, tone }: { pains: Pain[]; tone?: Tone }) {
  const terms = useOrgTerms();
  return (
    <Section eyebrow="이런 고민 있으신가요?" title={`${terms.owner}의 고민 ${pains.length}가지`} tone={tone}>
      <ol className="grid gap-10 md:grid-cols-3 md:gap-8">
        {pains.map((p, i) => (
          <li key={p.title}>
            <Reveal delay={i * 100} className="flex h-full flex-col gap-4 border-t border-border pt-6">
              <BigNumber n={i + 1} className="text-6xl" />
              <h3 className="text-xl font-bold tracking-tight">{p.title}</h3>
              <p className="text-muted-foreground">{p.body}</p>
            </Reveal>
          </li>
        ))}
      </ol>
    </Section>
  );
}

/** 기능 아이콘 원 색: 팔레트 연한 색 + 같은 계열 선 아이콘 (줄마다 돌아가며) */
const ICON_TONES = [
  'bg-pal-violet-soft text-accent-strong',
  'bg-pal-sky-soft text-pal-sky',
  'bg-pal-mint-soft text-pal-mint',
  'bg-pal-yellow-soft text-pal-yellow',
];

export interface Feature {
  icon: LucideIcon;
  title: string;
  body: string;
  points: string[];
  /** 예시 화면 (components/landing/demos) */
  demo: React.ReactNode;
}

/**
 * 기능 블록: 큰 번호 → 굵은 제목 → 설명 → 체크리스트, 옆에 예시 화면(너비 약 57%).
 * 줄마다 좌우를 바꾼다
 */
export function FeatureSection({ id, eyebrow, title, features, start = 1, tone }: {
  id?: string;
  eyebrow: string;
  title: string;
  features: Feature[];
  /** 번호 시작 (직원 화면 소개처럼 이어지는 섹션) */
  start?: number;
  tone?: Tone;
}) {
  return (
    <Section id={id} eyebrow={eyebrow} title={title} tone={tone}>
      <div className="flex flex-col gap-24 md:gap-32">
        {features.map((f, i) => {
          const flip = i % 2 === 1;
          return (
            <Reveal key={f.title}>
              <div data-testid="feature" className={`grid items-center gap-10 md:gap-16 ${
                flip ? 'md:grid-cols-[minmax(0,1.35fr)_minmax(0,1fr)]' : 'md:grid-cols-[minmax(0,1fr)_minmax(0,1.35fr)]'}`}>
                <div className={`flex flex-col gap-4 ${flip ? 'md:order-2' : ''}`}>
                  <BigNumber n={start + i} className="text-5xl md:text-6xl" />
                  <div className="flex items-center gap-3">
                    <span className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-full ${ICON_TONES[(start + i - 1) % ICON_TONES.length]}`}>
                      <f.icon className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
                    </span>
                    <h3 className="text-3xl font-bold tracking-tight md:text-4xl">{f.title}</h3>
                  </div>
                  <p className="text-lg text-muted-foreground">{f.body}</p>
                  <ul className="mt-2 flex flex-col gap-2 border-t border-border pt-4">
                    {f.points.map((point) => (
                      <li key={point} className="flex items-start gap-2">
                        <Check className="mt-1 h-4 w-4 shrink-0 text-muted-foreground" aria-hidden="true" /> {point}
                      </li>
                    ))}
                  </ul>
                </div>
                {/* 넓은 자리에서는 휴대폰 예시 화면을 1.3배까지 키운다 */}
                <div className="flex min-w-0 flex-wrap items-start justify-center gap-6"><DemoZoom zoom={1.3}>{f.demo}</DemoZoom></div>
              </div>
            </Reveal>
          );
        })}
      </div>
    </Section>
  );
}

/**
 * "한 달이 이렇게 흘러가요": 4단계를 가로로(모바일은 세로) 잇는 선 + 큰 단계 번호.
 * demo가 있으면 단계마다 작은 예시 화면을 붙인다
 */
export function FlowSection({ steps, tone, id = 'how-it-works' }: {
  steps: { title: string; body: string; demo?: React.ReactNode }[];
  tone?: Tone;
  id?: string;
}) {
  return (
    <Section id={id} eyebrow="이용 방법" title="한 달이 이렇게 흘러가요" tone={tone}>
      <ol className="relative grid gap-12 md:grid-cols-4 md:gap-8">
        {/* 넓은 화면: 번호를 잇는 가로선. 좁은 화면: 왼쪽 세로선 */}
        <span aria-hidden="true" className="absolute top-7 right-0 left-0 hidden h-px bg-border md:block" />
        <span aria-hidden="true" className="absolute top-0 bottom-0 left-7 w-px bg-border md:hidden" />
        {steps.map((s, i) => (
          <li key={s.title} className="relative flex flex-col gap-4 pl-20 md:pl-0">
            <span className="absolute top-0 left-0 flex h-14 w-14 items-center justify-center rounded-full border border-border bg-background text-2xl font-bold tabular-nums text-accent-strong md:static">
              {i + 1}
            </span>
            <h3 className="text-xl font-bold tracking-tight">{s.title}</h3>
            <p className="text-muted-foreground">{s.body}</p>
            {s.demo && <div className="mt-2 flex justify-start">{s.demo}</div>}
          </li>
        ))}
      </ol>
    </Section>
  );
}

/** 아직 없는 기능: 점선 카드 + "준비 중" (있는 것처럼 쓰지 않는다) */
export function ComingSoonSection({ items, tone }: { items: Pain[]; tone?: Tone }) {
  return (
    <Section eyebrow="준비 중" title="이런 기능도 준비하고 있어요" description="아직 쓸 수 없는 기능이에요. 나오면 알려 드릴게요." tone={tone}>
      <ul className="grid gap-4 md:grid-cols-3" data-testid="coming-soon">
        {items.map((u, i) => (
          <li key={u.title}>
            <Reveal delay={i * 100} className="h-full">
              <div className="flex h-full flex-col gap-3 rounded-xl border border-dashed border-border bg-background p-6">
                <span className="flex items-center justify-between gap-2">
                  {u.icon && <u.icon className="h-5 w-5 text-muted-foreground" strokeWidth={1.5} aria-hidden="true" />}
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
export function PricingSection({ loggedIn, note, tone }: { loggedIn: boolean; note?: string; tone?: Tone }) {
  const terms = useOrgTerms();
  const cta = startCta(loggedIn);
  // 요금 카드 버튼: 로그인 전에는 카드별 문구로 회원가입, 로그인 후에는 "내 일터로"
  const planCta = (label: string) => (loggedIn ? cta : { label, to: cta.to });
  return (
    <Section id="pricing" eyebrow="요금" title="베타 기간에는 모든 기능이 무료예요"
      description="정식 출시 후 적용될 요금이에요." tone={tone}>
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

export function FaqSection({ faqs, tone }: { faqs: { q: string; a: string }[]; tone?: Tone }) {
  return (
    <Section id="faq" eyebrow="FAQ" title="자주 묻는 질문" tone={tone}>
      <Reveal className="w-full max-w-3xl">
        <Accordion type="single" collapsible className="rounded-xl border border-border bg-background px-6 md:px-8">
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

const TONE_BG: Record<Tone, string> = {
  plain: '',
  violet: 'bg-pal-violet-soft',
  sky: 'bg-pal-sky-soft',
  mint: 'bg-pal-mint-soft',
};


/** 섹션: 작은 회색 라벨 + 큰 굵은 제목, 왼쪽 정렬, 위아래 여백 넉넉하게 */
export function Section({ id, eyebrow, title, description, tone = 'plain', children }: {
  id?: string;
  eyebrow: string;
  title: string;
  description?: string;
  tone?: Tone;
  children: React.ReactNode;
}) {
  return (
    // scroll-mt: 고정 헤더에 제목이 가려지지 않게
    <section id={id} data-tone={tone}
      className={`scroll-mt-20 px-5 py-24 md:scroll-mt-24 md:px-8 md:py-36 ${TONE_BG[tone]}`}>
      <div className="mx-auto flex max-w-6xl flex-col gap-14 md:gap-20">
        <Reveal className="flex max-w-3xl flex-col gap-4">
          <p className="text-sm font-medium text-muted-foreground">{eyebrow}</p>
          <h2 className="text-4xl font-bold leading-tight tracking-tight md:text-5xl">{title}</h2>
          {description && <p className="text-lg text-muted-foreground">{description}</p>}
        </Reveal>
        {children}
      </div>
    </section>
  );
}
