import { Link } from 'react-router';
import { ArrowUpRight, Check, Clock, type LucideIcon } from 'lucide-react';
import { DemoZoom } from '@/components/landing/demos';
import { StartButton } from '@/components/landing/landing-header';
import { Reveal } from '@/components/landing/reveal';
import { Accordion, AccordionContent, AccordionItem, AccordionTrigger } from '@/components/ui/accordion';
import { BrandLogo } from '@/components/ui/brand-logo';
import { type LandingNavItem, scrollToSection, startCta, type Tone } from '@/lib/landing';
import { josa, type OrgTerms, termsFor } from '@/lib/orgTerms';
import { useOrgTerms } from '@/lib/useOrgTerms';

// 랜딩 페이지(/, /store, /academy) 공통 조각. 업종별 내용은 각 페이지가 넘긴다.
// 시각 규칙: 평평한 단색 팔레트(보라 메인 + 하늘·민트·노랑, index.css --pal-*), 핵심 숫자·버튼은 보라.
// 페이지 바탕은 흰색, 색 섹션은 좌우 여백을 둔 둥근 패널(라벤더 / 회청색 두 가지만). 화면 끝까지 꽉 찬 색 띠는 쓰지 않는다.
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

/**
 * 랜딩 공통 카드: 둥근 모서리(rounded-2xl), 1px 테두리, 넉넉한 안쪽 여백, 그림자 없음 (고민·한 달 흐름·다른 점·누가 어떤 화면·비교표·요금).
 * 어느 섹션에서든 흰 바탕 + 연회색 1px 테두리
 */
export function LandingCard({ className = '', padded = true, children }: { className?: string; padded?: boolean; children: React.ReactNode }) {
  return (
    <div data-card="" className={`rounded-2xl border border-border bg-background ${padded ? 'p-6 md:p-8' : ''} ${className}`}>
      {children}
    </div>
  );
}

/** 큰 번호(옅은 회색) — 고민·기능·단계 앞에 쓴다 */
const BigNumber = ({ n, className = '' }: { n: number; className?: string }) => (
  <span aria-hidden="true" className={`font-bold leading-none tabular-nums tracking-tight text-accent-strong/25 ${className}`}>
    {String(n).padStart(2, '0')}
  </span>
);

/** 고민 3가지: 카드마다 큰 번호 + 굵은 한 줄 + 설명, 3단 (모바일은 세로) */
export function PainSection({ pains, tone }: { pains: Pain[]; tone?: Tone }) {
  const terms = useOrgTerms();
  return (
    <Section eyebrow="이런 고민 있으신가요?" title={`${terms.owner}의 고민 ${pains.length}가지`} tone={tone}>
      <ol className="grid gap-5 md:grid-cols-3 md:gap-6">
        {pains.map((p, i) => (
          <li key={p.title}>
            <Reveal delay={i * 100} className="h-full">
              <LandingCard className="flex h-full flex-col gap-4">
                <BigNumber n={i + 1} className="text-6xl" />
                <h3 className="text-xl font-bold tracking-tight">{p.title}</h3>
                <p className="text-muted-foreground">{p.body}</p>
              </LandingCard>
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
 * "한 달이 이렇게 흘러가요": 단계마다 카드(번호·제목·설명·예시 화면). 넓은 화면(lg)은 4단 가로, 좁으면 세로.
 * 단계를 잇는 선은 카드 뒤에 깔려 카드 위쪽 번호끼리 이어진다 (카드 사이 틈으로만 보인다).
 * 좁은 화면에서 왼쪽 들여쓰기를 두지 않는다 (예전 pl-20이 351px에서 가로 넘침을 냈다)
 */
export function FlowSection({ steps, tone, id = 'how-it-works' }: {
  steps: { title: string; body: string; demo?: React.ReactNode }[];
  tone?: Tone;
  id?: string;
}) {
  return (
    <Section id={id} eyebrow="이용 방법" title="한 달이 이렇게 흘러가요" tone={tone}>
      <ol className="relative grid gap-6 lg:grid-cols-4">
        {/* 번호 원의 가운데(카드 안쪽 여백 24px + 반지름 24px = 48px)를 지나는 선. 넓은 화면은 가로, 좁은 화면은 세로 */}
        <span aria-hidden="true" className="absolute top-12 right-0 left-0 hidden h-px bg-accent-strong/30 lg:block" />
        <span aria-hidden="true" className="absolute top-0 bottom-0 left-12 w-px bg-accent-strong/30 lg:hidden" />
        {steps.map((s, i) => (
          <li key={s.title} className="relative min-w-0">
            {/* 선 위치를 맞추려고 안쪽 여백을 모든 폭에서 24px로 고정 */}
            <LandingCard padded={false} className="flex h-full flex-col gap-4 p-6">
              <span className="flex h-12 w-12 items-center justify-center rounded-full border border-accent-strong/30 bg-pal-violet-soft text-xl font-bold tabular-nums text-accent-strong">
                {i + 1}
              </span>
              <h3 className="text-xl font-bold tracking-tight">{s.title}</h3>
              <p className="text-muted-foreground">{s.body}</p>
              {s.demo && <div className="mt-auto flex min-w-0 justify-start pt-2">{s.demo}</div>}
            </LandingCard>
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

/** 첫 화면(/) 요금 카드의 용어: 업종을 고르기 전이라 두 업종을 함께 쓴다 */
const COMMON_TERMS: OrgTerms = { ...termsFor('STORE'), org: '매장·학원', member: '직원·강사', manager: '매니저·실장님' };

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
// common: 첫 화면(/)처럼 업종을 고르기 전이면 한 업종에만 있는 항목은 뺀다
const proFeatures = (t: OrgTerms, common = false): PlanFeature[] => [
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
  ...(t.type === 'STORE' && !common ? [{ label: `${t.org} 출근 인증`, soon: true }] : []),
  { label: '근태 엑셀 내보내기', soon: true },
];


/**
 * 요금: 무료 | 프로 월간 | 프로 연간. 1280px 이상 3열, 좁으면 세로로 쌓고 프로 연간 → 프로 월간 → 무료 순서.
 * common: 첫 화면(/)용. 두 업종에 공통인 항목만, 용어는 "매장·학원" / "직원·강사"
 */
export function PricingSection({ loggedIn, note, tone, common = false, footer }: {
  loggedIn: boolean;
  note?: string;
  tone?: Tone;
  common?: boolean;
  /** 카드 아래 (첫 화면의 "매장 요금 자세히 / 학원 요금 자세히" 링크) */
  footer?: React.ReactNode;
}) {
  const orgTerms = useOrgTerms();
  const terms = common ? COMMON_TERMS : orgTerms;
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
            subnote="언제든 해지 가능" features={proFeatures(terms, common)}
            button={<StartButton {...planCta('프로 시작하기')} variant="outline" className="justify-center py-3" />}
            buttonNote="베타 기간에는 무료예요" />
        </Reveal>
        <Reveal delay={200} className="order-1 h-full xl:order-3">
          <PlanCard name="프로 연간" tagline={`${josa(terms.member, '이')} 늘어도 보상까지 자동으로`} featured
            price="99,000원" period="/ 년" priceBadge="2개월 무료" note={`${terms.org}당 · 월 8,250원꼴`}
            features={proFeatures(terms, common)}
            button={<StartButton {...planCta('프로 연간으로 시작하기')} className="justify-center py-3" />}
            buttonNote="베타 기간에는 무료예요" />
        </Reveal>
      </div>
      {note && <p className="text-sm text-muted-foreground">{note}</p>}
      {footer}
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

/**
 * 마지막 행동 유도: 진한 보라 단색 패널(그라데이션 아님) + 흰 글씨 + 흰 버튼, 왼쪽 정렬.
 * 색은 accent-strong / accent-strong-foreground 한 쌍이라 다크 모드에서는 둘이 함께 뒤집힌다
 */
export function FinalCta({ loggedIn, title, body }: { loggedIn: boolean; title: React.ReactNode; body: string }) {
  const cta = startCta(loggedIn);
  return (
    <section data-final-cta="" className={`${PANEL_OUTER} pb-16 md:pb-24`}>
      <div data-panel="" className={`${PANEL} bg-accent-strong text-accent-strong-foreground`}>
        <Reveal className="mx-auto flex max-w-6xl flex-col items-start gap-5">
          <h2 className="text-3xl font-semibold leading-tight tracking-tight md:text-4xl">{title}</h2>
          <p className="text-accent-strong-foreground/85">{body}</p>
          <Link to={cta.to}
            className="inline-flex items-center gap-1.5 rounded-xl bg-accent-strong-foreground px-6 py-3 font-medium text-accent-strong transition-opacity hover:opacity-90">
            {cta.label} <ArrowUpRight className="h-4 w-4" aria-hidden="true" />
          </Link>
        </Reveal>
      </div>
    </section>
  );
}

export function LandingFooter({ loggedIn, nav }: { loggedIn: boolean; nav: LandingNavItem[] }) {
  return (
    <footer className="border-t border-border">
      <div className="mx-auto flex max-w-6xl flex-col gap-6 px-5 py-10 md:flex-row md:items-center md:justify-between md:px-8">
        <div className="flex flex-col gap-2">
          <BrandLogo />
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
  name, tagline, price, period, priceBadge, note, subnote, featured = false,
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
  /**
   * 추천 카드(프로 연간)만 예외로 강조: 로고와 같은 보라→파랑 그라데이션 2px 테두리, 아래쪽 옅은 보라 그림자,
   * 위쪽 테두리에 걸친 "추천" 배지, 보라 가격, 3열(xl)에서 살짝 위로
   */
  featured?: boolean;
  features: PlanFeature[];
  button: React.ReactNode;
  /** 버튼 아래 작은 안내 ("카드 등록 필요 없음") */
  buttonNote: string;
}) {
  const card = (
    // 공통 카드. 추천 카드는 바깥 틀의 2px 그라데이션이 테두리가 된다
    <LandingCard className={`flex h-full flex-col gap-6 ${featured ? 'rounded-[14px]! border-0!' : ''}`}>
      <div className="flex flex-col gap-1">
        <h3 className="text-xl font-semibold tracking-tight">{name}</h3>
        <p className="text-sm text-muted-foreground">{tagline}</p>
      </div>
      <div className="flex flex-col gap-1">
        <p className="flex flex-wrap items-baseline gap-x-1.5">
          <span className={`text-4xl font-semibold tracking-tight tabular-nums ${featured ? 'text-accent-strong' : ''}`}>{price}</span>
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
    </LandingCard>
  );
  if (!featured) return card;
  return (
    // 그라데이션은 로고와 이 카드만 예외 (테스트 예외 목록: data-gradient-exception)
    <div data-gradient-exception="" data-featured-plan=""
      className="relative h-full rounded-2xl bg-gradient-to-br from-violet-600 to-sky-400 p-[2px] shadow-[0_14px_24px_-18px] shadow-violet-600/60 xl:-translate-y-3">
      <span className="absolute -top-3 left-6 z-10 rounded-full bg-accent-strong px-3 py-1 text-xs font-semibold text-accent-strong-foreground">추천</span>
      {card}
    </div>
  );
}

/** 패널 색: 라벤더 / 회청색 두 가지만. 흰 섹션은 패널 바탕 없이 같은 틀 (내용 왼쪽 끝이 패널 섹션과 맞는다) */
const TONE_BG: Record<Tone, string> = {
  plain: '',
  violet: 'bg-pal-violet-soft',
  slate: 'bg-pal-slate-soft',
};

/** 섹션 바깥: 화면 가장자리와 패널 사이 여백(모바일 12px, md 24px, lg 32px) + 섹션 사이 간격 */
const PANEL_OUTER = 'px-3 py-3 md:px-6 md:py-5 lg:px-8';
/** 둥근 패널: 경계선 없이 색 면과 둥근 모서리로만 나눈다 */
const PANEL = 'rounded-[2rem] px-5 py-20 md:px-8 md:py-28';


/** 섹션: 둥근 패널 안에 작은 회색 라벨 + 큰 굵은 제목, 왼쪽 정렬, 위아래 여백 넉넉하게 */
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
    <section id={id} data-tone={tone} className={`scroll-mt-20 md:scroll-mt-24 ${PANEL_OUTER}`}>
      <div data-panel="" className={`${PANEL} ${TONE_BG[tone]}`}>
        <div className="mx-auto flex max-w-6xl flex-col gap-14 md:gap-20">
          <Reveal className="flex max-w-3xl flex-col gap-4">
            <p className="text-sm font-medium text-muted-foreground">{eyebrow}</p>
            <h2 className="text-4xl font-bold leading-tight tracking-tight md:text-5xl">{title}</h2>
            {description && <p className="text-lg text-muted-foreground">{description}</p>}
          </Reveal>
          {children}
        </div>
      </div>
    </section>
  );
}
