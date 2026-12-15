import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import {
  ArrowUpRight, Bell, CalendarDays, Calculator, Check, Clock, FileSpreadsheet, Gift, Lock, MessageCircleQuestion, Sparkles,
  Star, Tablet, UserMinus, Wallet, type LucideIcon,
} from 'lucide-react';
import { isLoggedIn } from '@/api/auth';
import type { StoreType } from '@/api/store';
import { LandingHeader, StartButton } from '@/components/landing/landing-header';
import {
  AttendancePreview, ClockInPreview, ClosingPreview, CouponPreview, PayrollPreview, RewardPreview, RewardProgressPreview,
  SchedulePreview,
} from '@/components/landing/previews';
import { Reveal } from '@/components/landing/reveal';
import { Accordion, AccordionContent, AccordionItem, AccordionTrigger } from '@/components/ui/accordion';
import { BrandLogo } from '@/components/ui/brand-logo';
import { LANDING_SECTIONS, scrollToSection, startCta } from '@/lib/landing';
import { josa, type OrgTerms, storeTypeFromParam, termsFor } from '@/lib/orgTerms';
import { OrgTermsProvider } from '@/components/ui/org-terms-provider';

// 처음 온 사람에게 서비스를 소개하는 첫 화면 (로그인 없이 접근). 로그인 상태면 시작 버튼만 "내 일터로"가 된다.
// 히어로·CTA는 공통이고, 업종 탭(알바 매장 / 학원, ?for=academy)에 따라 고민·기능·이용 방법·FAQ가 바뀐다.
// 학원 탭의 학생 출석·보상·학부모 조회는 아직 없는 기능이라 "준비 중"으로만 보여 준다
// 신뢰 요소(후기·별점·사용 매장 수·로고)는 실제 데이터가 생기기 전까지 넣지 않는다

const COPYRIGHT_YEAR = new Date().getFullYear();

const STORE_FAQS = [
  {
    q: '5인 미만 매장도 쓸 수 있나요?',
    a: '네. 매장 규모와 상관없이 쓸 수 있어요. 사장님이 매장을 만들고 직원을 한 명씩 초대하면 돼요.',
  },
  {
    q: '직원도 따로 가입해야 하나요?',
    a: '네. 직원도 각자 계정을 만들어요. 사장님이 발급한 초대 코드로 가입 신청을 하고, 사장님이 승인하면 매장에 합류해요. 한 계정으로 여러 매장에서 일할 수도 있어요.',
  },
  {
    q: '쿠폰 비용은 누가 내나요?',
    a: '쿠폰은 "음료 1잔 무료"처럼 매장이 직접 제공하는 혜택이에요. HR Reward가 쿠폰을 팔거나 결제를 받지 않고, 혜택 비용은 매장이 부담해요. 직원이 쿠폰 코드를 보여 주면 매장에서 사용 처리해요.',
  },
  {
    q: '현금 보너스도 줄 수 있나요?',
    a: '쿠폰 이름은 자유롭게 정할 수 있어서 "현금 10만원"처럼 만들 수도 있어요. 다만 HR Reward가 실제로 돈을 보내지는 않고, 근태에 따라 지급하는 현금은 임금에 해당할 수 있어요. 현금은 급여와 함께 지급하고 신고해 주세요. 마감된 근태 기록을 근거 자료로 참고할 수 있어요.',
  },
  {
    q: '근무 기록은 나중에 수정할 수 있나요?',
    a: '마감 전에는 사장님·매니저가 근무 일정을 고칠 수 있어요(이미 출근 기록이 있는 근무는 제외). 월 근태를 마감하면 그 기간의 기록이 확정되어 바꿀 수 없고, 보상은 마감된 기록으로 판단해요. 고쳐야 하면 사장님이 마감을 취소한 뒤 고칠 수 있어요. 보상 쿠폰이 이미 지급된 마감은 취소할 수 없어요. 출퇴근 시각 자체를 고치는 기능은 아직 없어요.',
  },
];

interface LandingContent {
  keywords: string[];
  pains: { icon: LucideIcon; title: string; body: string }[];
  features: { icon: LucideIcon; title: string; body: string; points: string[]; preview: React.ReactNode }[];
  /** 아직 없는 기능 ("준비 중" 카드로만 보여 준다) */
  upcoming: { icon: LucideIcon; title: string; body: string }[];
  steps: { title: string; body: string }[];
  member: { title: string; description: string; previews: React.ReactNode[] };
  faqs: { q: string; a: string }[];
}

const CONTENT: Record<StoreType, LandingContent> = {
  STORE: {
    keywords: ['근무표', '출퇴근', '주휴 대상 자동 표시', '근태 마감', '보상 쿠폰', '개근 보상'],
    pains: [
      {
        icon: UserMinus,
        title: '잦은 알바 이탈',
        body: '성실하게 일한 직원과 그렇지 않은 직원이 똑같이 대우받으면, 성실한 직원부터 떠나요.',
      },
      {
        icon: FileSpreadsheet,
        title: '엑셀로 하는 근태 관리',
        body: '출퇴근 시간을 메신저와 엑셀로 모으고, 월말마다 지각·결근을 손으로 세고 있지 않나요?',
      },
      {
        icon: Calculator,
        title: '헷갈리는 주휴·휴게 계산',
        body: '이번 주 주휴 대상인지, 휴게시간은 몇 분 줘야 하는지 매번 찾아보게 돼요.',
      },
    ],
    features: [
      {
        icon: CalendarDays,
        title: '근무표',
        body: '주 단위로 근무를 짜고, 지난주 근무표를 그대로 복사해 쓸 수 있어요.',
        points: ['주 15시간 이상이면 주휴 대상으로 자동 표시', '근무 길이에 맞는 법정 휴게시간 안내', '분할 근무·야간 근무 지원'],
        preview: <SchedulePreview />,
      },
      {
        icon: Clock,
        title: '출퇴근',
        body: '직원은 자기 휴대폰에서 버튼 한 번으로 출근·퇴근해요.',
        points: ['매장에서 정한 허용 시간으로 지각·조퇴 자동 판정', '퇴근을 안 찍은 기록은 미퇴근으로 표시', '오늘 누가 근무 중인지 한눈에'],
        preview: <AttendancePreview />,
      },
      {
        icon: Lock,
        title: '근태 마감',
        body: '한 달 근무를 확인하고 마감하면 그 달의 기록이 확정돼요.',
        points: ['직원별 근무일·실근무·지각·결근 집계', '마감한 기간의 근무는 바뀌지 않음', '보상은 마감된 기록으로만 판단'],
        preview: <ClosingPreview />,
      },
      {
        icon: Gift,
        title: '보상 쿠폰',
        body: '개근·누적 근무 같은 보상 규칙을 정해 두면, 마감할 때 대상자가 자동으로 계산돼요.',
        points: ['사장님이 확인하고 승인해야 지급', '"음료 1잔 무료"처럼 매장 혜택을 쿠폰으로', '규칙 없이 직접 쿠폰을 줄 수도 있어요'],
        preview: <RewardPreview />,
      },
    ],
    upcoming: [],
    steps: [
      { title: '근무', body: '직원은 근무표대로 출근·퇴근 버튼만 눌러요.' },
      { title: '월 마감', body: '사장님이 한 달 기록을 확인하고 마감해요.' },
      { title: '보상 자동 계산', body: '정해 둔 규칙으로 보상 대상이 계산돼요.' },
      { title: '쿠폰 지급', body: '승인하면 직원 쿠폰함에 바로 들어가요.' },
    ],
    member: {
      title: '내 근무와 보상이 눈에 보여요',
      description: '직원은 휴대폰으로 출퇴근하고, 이번 달 보상까지 얼마나 남았는지 바로 확인해요.',
      previews: [<ClockInPreview key="clock" />, <RewardProgressPreview key="reward" />, <CouponPreview key="coupon" />],
    },
    faqs: STORE_FAQS,
  },
  ACADEMY: {
    keywords: ['강사 근무표', '강사 출퇴근', '대타', '강사 급여 계산', '임금명세서', '3.3% 원천징수 안내'],
    pains: [
      {
        icon: FileSpreadsheet,
        title: '강사 근무·급여 정리',
        body: '강사별 수업 시간을 메신저로 모으고, 월말마다 급여를 엑셀로 계산하고 있지 않나요?',
      },
      {
        icon: MessageCircleQuestion,
        title: '"우리 아이 도착했나요?"',
        body: '아이가 학원에 잘 왔는지, 언제 나갔는지 묻는 연락에 수업 중에도 일일이 답하게 돼요.',
      },
      {
        icon: Star,
        title: '아이들 동기 부여',
        body: '칭찬 스티커와 간식 보상, 누가 몇 번 왔는지 종이에 세다 보면 금방 흐지부지돼요.',
      },
    ],
    features: [
      {
        icon: CalendarDays,
        title: '강사 근무표',
        body: '주 단위로 강사 근무를 짜고, 지난주 근무표를 그대로 복사해 쓸 수 있어요.',
        points: ['주 15시간 이상이면 주휴 대상으로 자동 표시', '근무 길이에 맞는 법정 휴게시간 안내', '못 나오는 날은 동료 강사에게 대타 요청'],
        preview: <SchedulePreview />,
      },
      {
        icon: Clock,
        title: '강사 출퇴근',
        body: '강사는 자기 휴대폰에서 버튼 한 번으로 출근·퇴근해요.',
        points: ['학원에서 정한 허용 시간으로 지각·조퇴 자동 판정', '퇴근을 안 찍은 기록은 미퇴근으로 표시', '오늘 누가 근무 중인지 한눈에'],
        preview: <AttendancePreview />,
      },
      {
        icon: Wallet,
        title: '강사 급여',
        body: '근태 기록으로 강사별 예상 급여를 계산하고, 월 마감하면 임금명세서가 만들어져요.',
        points: ['강사별 시급·공제 방식(4대보험 / 3.3%) 설정', '주휴·야간·연장 가산 자동 계산', '임금명세서 PDF 저장'],
        preview: <PayrollPreview />,
      },
    ],
    upcoming: [
      { icon: Tablet, title: '태블릿 출석 체크', body: '학생은 입구 태블릿에 번호(PIN)만 누르면 등원·하원이 기록돼요. 학생 계정이 없어도 돼요.' },
      { icon: Gift, title: '출석 포인트 보상', body: '출석 N번·개근하면 포인트가 쌓이고, 간식 쿠폰으로 바꿔요. 태블릿에서 바로 내 포인트를 봐요.' },
      { icon: Bell, title: '학부모 조회', body: '학부모는 앱에서 자녀의 등원·하원 기록과 포인트를 확인해요.' },
    ],
    steps: [
      { title: '강사 근무', body: '강사는 근무표대로 출근·퇴근 버튼만 눌러요.' },
      { title: '월 마감', body: '원장님이 한 달 기록을 확인하고 마감해요.' },
      { title: '급여 확정', body: '시급을 정한 강사의 급여가 확정돼요.' },
      { title: '임금명세서', body: '강사는 자기 명세서를 바로 확인하고 저장해요.' },
    ],
    member: {
      title: '내 근무와 급여가 눈에 보여요',
      description: '강사는 휴대폰으로 출퇴근하고, 이번 달 근무와 보상을 바로 확인해요.',
      previews: [<ClockInPreview key="clock" />, <RewardProgressPreview key="reward" />, <CouponPreview key="coupon" />],
    },
    faqs: [
      {
        q: '학생도 가입해야 하나요?',
        a: '아니요. 학생 출석은 입구 태블릿에 번호(PIN)를 누르는 방식으로 준비 중이고, 학생 계정은 필요 없어요. 지금은 강사 근무표·출퇴근·대타·급여를 쓸 수 있어요.',
      },
      {
        q: '3.3% 프리랜서 강사도 관리할 수 있나요?',
        a: '네. 강사별로 공제 방식(4대보험 / 3.3% 사업소득)을 정할 수 있어요. 다만 실제로 근로자인지는 계약 내용과 일하는 방식으로 판단되니, 근로계약을 맺고 일하면 보통 근로소득(4대보험)이 맞아요.',
      },
      {
        q: '학원과 알바 매장을 함께 운영해도 되나요?',
        a: '네. 한 계정으로 여러 곳을 만들 수 있고, 만들 때 매장인지 학원인지 골라요. 종류는 만든 뒤에 바꿀 수 없어요.',
      },
      {
        q: '학부모 앱이 따로 있나요?',
        a: '학부모 조회는 준비 중이에요. 나오면 학부모도 같은 서비스에 가입하고, 원장님이 준 연결 코드로 자녀를 연결해요.',
      },
    ],
  },
};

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
  { label: `${t.org} 출근 인증`, soon: true },
  { label: '근태 엑셀 내보내기', soon: true },
];


export default function LandingPage() {
  const loggedIn = isLoggedIn();
  const cta = startCta(loggedIn);
  // 요금 카드 버튼: 로그인 전에는 카드별 문구로 회원가입, 로그인 후에는 "내 일터로"
  const planCta = (label: string) => (loggedIn ? cta : { label, to: cta.to });
  // 업종 탭: 주소(?for=academy)에 담아 공유·새로고침해도 유지한다
  const [searchParams, setSearchParams] = useSearchParams();
  const tab = storeTypeFromParam(searchParams.get('for'));
  const content = CONTENT[tab];
  const terms = termsFor(tab);
  const selectTab = (next: StoreType) =>
    setSearchParams(next === 'ACADEMY' ? { for: 'academy' } : {}, { replace: true, preventScrollReset: true });

  // 다른 화면에서 /#faq처럼 들어오면 그 섹션으로
  useEffect(() => {
    const id = window.location.hash.slice(1);
    if (LANDING_SECTIONS.some((s) => s.id === id)) document.getElementById(id)?.scrollIntoView();
  }, []);

  return (
    // 색 번짐 장식이 화면 밖으로 나가도 가로 스크롤이 생기지 않게 자른다 (clip은 sticky·fixed를 깨지 않는다)
    <div className="min-h-[100dvh] overflow-x-clip font-geist">
      <LandingHeader loggedIn={loggedIn} />

      <main>
        {/* 히어로 */}
        <section className="relative isolate overflow-hidden px-5 pt-32 pb-16 md:px-8 md:pt-44 md:pb-24">
          <div aria-hidden className="pointer-events-none absolute inset-0 -z-10">
            <div className="absolute -top-32 left-1/2 h-[28rem] w-[28rem] -translate-x-[85%] rounded-full bg-violet-400/30 blur-3xl" />
            <div className="absolute -top-10 left-1/2 h-[24rem] w-[24rem] translate-x-[5%] rounded-full bg-sky-300/30 blur-3xl" />
            <div className="absolute top-56 left-1/2 h-[20rem] w-[20rem] -translate-x-1/2 rounded-full bg-fuchsia-300/20 blur-3xl" />
          </div>
          <div className="mx-auto flex max-w-4xl flex-col items-center gap-6 text-center">
            <span className="animate-element animate-delay-100 flex items-center gap-1.5 rounded-full border border-violet-300/60 bg-background/60 px-3 py-1 text-xs font-medium text-violet-700 backdrop-blur dark:border-violet-700 dark:text-violet-300">
              <Sparkles className="h-3.5 w-3.5" /> 알바 매장·학원을 위한 근태·보상 관리
            </span>
            <h1 className="animate-element animate-delay-200 text-4xl font-semibold leading-tight tracking-tight sm:text-6xl md:text-7xl">
              일한 만큼,<br />
              <span className="bg-gradient-to-r from-violet-600 to-sky-500 bg-clip-text text-transparent">제대로 보상받는 일터</span>
            </h1>
            <p className="animate-element animate-delay-300 max-w-2xl text-base text-muted-foreground sm:text-lg">
              출퇴근 기록부터 근태 마감, 보상까지. 알바 매장과 학원 운영에 필요한 근태와 보상을 한 곳에서 관리하세요.
            </p>
            <div className="animate-element animate-delay-400 flex flex-wrap items-center justify-center gap-3">
              <StartButton {...cta} className="px-6 py-3 text-base" />
              <a href="#features" onClick={(e) => { e.preventDefault(); scrollToSection('features'); }}
                className="rounded-2xl border border-border bg-background/60 px-6 py-3 text-base font-medium backdrop-blur transition-colors hover:bg-foreground/5">
                기능 살펴보기
              </a>
              {/* TODO(배포 후): 데모 계정으로 둘러보기 버튼 자리
                  <Link to="/demo?as=owner">데모로 둘러보기 (사장님)</Link>
                  <Link to="/demo?as=employee">데모로 둘러보기 (직원)</Link> */}
            </div>
            <p className="animate-element animate-delay-500 text-sm text-muted-foreground">베타 기간 무료 · 카드 등록 필요 없음</p>
          </div>
        </section>

        <IndustryTabs value={tab} onChange={selectTab} />

        {/* 여기부터 요금까지는 고른 업종의 내용과 용어(매장/학원, 직원/강사) */}
        <OrgTermsProvider type={tab}>
        <KeywordBand keywords={content.keywords} />

        {/* 사장님·원장님의 고민 */}
        <Section eyebrow="이런 고민 있으신가요?" title={`${terms.owner}의 고민 3가지`}>
          <div className="grid gap-4 md:grid-cols-3">
            {content.pains.map((p, i) => (
              <Reveal key={p.title} delay={i * 100} className="h-full">
                <div className="flex h-full flex-col gap-3 rounded-3xl border border-border p-6">
                  <span className="flex h-10 w-10 items-center justify-center rounded-2xl bg-violet-500/10 text-violet-600">
                    <p.icon className="h-5 w-5" />
                  </span>
                  <h3 className="text-lg font-semibold">{p.title}</h3>
                  <p className="text-muted-foreground">{p.body}</p>
                </div>
              </Reveal>
            ))}
          </div>
        </Section>

        {/* 주요 기능 */}
        <Section id="features" eyebrow="주요 기능" title="근무부터 보상까지, 한 흐름으로">
          <div className="flex flex-col gap-16 md:gap-24">
            {content.features.map((f, i) => (
              <Reveal key={f.title}>
                <div className="grid items-center gap-8 md:grid-cols-2 md:gap-12">
                  <div className={`flex flex-col gap-4 ${i % 2 === 1 ? 'md:order-2' : ''}`}>
                    <span className="flex h-11 w-11 items-center justify-center rounded-2xl bg-gradient-to-br from-violet-600 to-sky-400 text-white">
                      <f.icon className="h-5 w-5" />
                    </span>
                    <h3 className="text-2xl font-semibold md:text-3xl">{f.title}</h3>
                    <p className="text-muted-foreground md:text-lg">{f.body}</p>
                    <ul className="flex flex-col gap-2">
                      {f.points.map((point) => (
                        <li key={point} className="flex items-start gap-2 text-sm">
                          <Check className="mt-0.5 h-4 w-4 shrink-0 text-violet-600" /> {point}
                        </li>
                      ))}
                    </ul>
                  </div>
                  <div className="min-w-0">{f.preview}</div>
                </div>
              </Reveal>
            ))}
          </div>
        </Section>

        {content.upcoming.length > 0 && (
          <Section eyebrow="준비 중" title="학생 출석과 보상도 곧 만나요"
            description="아이가 자기 출석과 보상을 직접 보고 힘을 내도록. 지금은 강사 관리 기능을 먼저 쓸 수 있어요.">
            <ul className="grid gap-4 md:grid-cols-3">
              {content.upcoming.map((u, i) => (
                <li key={u.title}>
                  <Reveal delay={i * 100} className="h-full">
                    <div className="flex h-full flex-col gap-3 rounded-3xl border border-dashed border-border p-6">
                      <span className="flex items-center justify-between gap-2">
                        <span className="flex h-10 w-10 items-center justify-center rounded-2xl bg-foreground/5 text-muted-foreground">
                          <u.icon className="h-5 w-5" />
                        </span>
                        <span className="rounded-full bg-foreground/5 px-2 py-0.5 text-xs font-medium text-muted-foreground">준비 중</span>
                      </span>
                      <h3 className="text-lg font-semibold">{u.title}</h3>
                      <p className="text-muted-foreground">{u.body}</p>
                    </div>
                  </Reveal>
                </li>
              ))}
            </ul>
          </Section>
        )}

        {/* 이용 방법 */}
        <Section id="how-it-works" eyebrow="이용 방법" title="한 달이 이렇게 흘러가요" tinted>
          <ol className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {content.steps.map((s, i) => (
              <li key={s.title}>
                <Reveal delay={i * 100} className="h-full">
                  <div className="flex h-full flex-col gap-3 rounded-3xl border border-border bg-background p-6">
                    <span className="flex h-9 w-9 items-center justify-center rounded-full bg-gradient-to-br from-violet-600 to-sky-400 text-sm font-semibold text-white">
                      {i + 1}
                    </span>
                    <h3 className="text-lg font-semibold">{s.title}</h3>
                    <p className="text-sm text-muted-foreground">{s.body}</p>
                  </div>
                </Reveal>
              </li>
            ))}
          </ol>
        </Section>

        {/* 직원·강사에게는 */}
        <Section eyebrow={`${terms.member}에게는`} title={content.member.title} description={content.member.description}>
          <div className="grid items-start gap-4 md:grid-cols-3">
            {content.member.previews.map((preview, i) => <Reveal key={i} delay={i * 100}>{preview}</Reveal>)}
          </div>
        </Section>

        {/* 요금: 무료 | 프로 월간 | 프로 연간. 1280px 이상 3열, 좁으면 세로로 쌓고 프로 연간 → 프로 월간 → 무료 순서 */}
        <Section id="pricing" eyebrow="요금" title="베타 기간에는 모든 기능이 무료예요"
          description="정식 출시 후 적용될 요금이에요." tinted>
          <div className="mx-auto grid w-full max-w-md items-stretch gap-5 xl:max-w-none xl:grid-cols-3">
            <Reveal className="order-3 h-full xl:order-1">
              <PlanCard name="무료" tagline={`작은 ${terms.org}에서 시작하기 좋아요`} price="0원" features={freeFeatures(terms)}
                button={<StartButton {...planCta('무료로 시작하기')} variant="outline" className="justify-center py-3" />}
                buttonNote="카드 등록 필요 없음" />
            </Reveal>
            <Reveal delay={100} className="order-2 h-full">
              <PlanCard name="프로 월간" tagline="부담 없이 한 달씩" price="9,900원" period="/ 월" note={`${terms.org}당`}
                subnote="언제든 해지 가능" features={proFeatures(terms)} highlight
                button={<StartButton {...planCta('프로 시작하기')} className="justify-center border border-transparent py-3" />}
                buttonNote="베타 기간에는 무료예요" />
            </Reveal>
            <Reveal delay={200} className="order-1 h-full xl:order-3">
              <div className="h-full rounded-3xl bg-gradient-to-br from-violet-500 to-sky-400 p-[1.5px] shadow-xl shadow-violet-500/15">
                <PlanCard name="프로 연간" tagline={`${josa(terms.member, '이')} 늘어도 보상까지 자동으로`} recommended featured highlight
                  price="99,000원" period="/ 년" priceBadge="2개월 무료" note={`${terms.org}당 · 월 8,250원꼴`}
                  features={proFeatures(terms)}
                  button={<StartButton {...planCta('프로 연간으로 시작하기')} variant="gradient" className="justify-center border border-transparent py-3" />}
                  buttonNote="베타 기간에는 무료예요" />
              </div>
            </Reveal>
          </div>
        </Section>

        {/* FAQ */}
        <Section id="faq" eyebrow="FAQ" title="자주 묻는 질문">
          {/* w-full: 세로 flex에서 mx-auto만 있으면 글자 길이만큼 줄어든다 */}
          <Reveal className="mx-auto w-full max-w-3xl">
            <Accordion type="single" collapsible className="rounded-3xl border border-border px-6 md:px-8">
              {content.faqs.map((f, i) => (
                <AccordionItem key={f.q} value={`faq-${i}`}>
                  <AccordionTrigger className="py-6 text-base hover:no-underline md:text-lg">{f.q}</AccordionTrigger>
                  <AccordionContent className="pb-6 text-muted-foreground md:text-base">{f.a}</AccordionContent>
                </AccordionItem>
              ))}
            </Accordion>
          </Reveal>
        </Section>

        </OrgTermsProvider>

        {/* 마지막 행동 유도 */}
        <section className="px-5 pb-20 md:px-8">
          <Reveal className="mx-auto max-w-6xl">
            <div className="relative overflow-hidden rounded-3xl bg-gradient-to-br from-violet-600 via-indigo-500 to-sky-400 px-6 py-14 text-center text-white md:py-20">
              <div aria-hidden className="absolute -top-24 -right-24 h-72 w-72 rounded-full bg-fuchsia-400/40 blur-3xl" />
              <div aria-hidden className="absolute -bottom-28 -left-16 h-80 w-80 rounded-full bg-sky-300/40 blur-3xl" />
              <div className="relative flex flex-col items-center gap-5">
                <h2 className="text-3xl font-semibold leading-tight md:text-4xl">
                  성실한 사람이 오래 머무는 일터,<br />오늘 시작해 보세요
                </h2>
                <p className="text-white/80">매장이나 학원을 만들고 초대 코드로 함께 일할 사람을 초대하면 바로 쓸 수 있어요.</p>
                <Link to={cta.to}
                  className="inline-flex items-center gap-1.5 rounded-2xl bg-white px-6 py-3 font-medium text-violet-700 transition-colors hover:bg-white/90">
                  {cta.label} <ArrowUpRight className="h-4 w-4" />
                </Link>
              </div>
            </div>
          </Reveal>
        </section>
      </main>

      <footer className="border-t border-border">
        <div className="mx-auto flex max-w-6xl flex-col gap-6 px-5 py-10 md:flex-row md:items-center md:justify-between md:px-8">
          <div className="flex flex-col gap-2">
            <BrandLogo />
            <p className="text-sm text-muted-foreground">일한 만큼, 제대로 보상받는 일터</p>
          </div>
          <nav aria-label="바닥글 메뉴">
            <ul className="flex flex-wrap gap-x-5 gap-y-2 text-sm text-muted-foreground">
              {LANDING_SECTIONS.map((s) => (
                <li key={s.id}>
                  <a href={`#${s.id}`} onClick={(e) => { e.preventDefault(); scrollToSection(s.id); }} className="hover:text-foreground">
                    {s.label}
                  </a>
                </li>
              ))}
              {!loggedIn && <li><Link to="/login" className="hover:text-foreground">로그인</Link></li>}
            </ul>
          </nav>
        </div>
        <p className="mx-auto max-w-6xl px-5 pb-8 text-xs text-muted-foreground md:px-8">© {COPYRIGHT_YEAR} HR Reward</p>
      </footer>
    </div>
  );
}

const INDUSTRY_TABS: { value: StoreType; label: string }[] = [
  { value: 'STORE', label: '알바 매장' },
  { value: 'ACADEMY', label: '학원' },
];

// 업종 탭. 고른 탭의 고민·기능·이용 방법·FAQ를 아래에 보여 준다
function IndustryTabs({ value, onChange }: { value: StoreType; onChange: (next: StoreType) => void }) {
  return (
    <div className="flex flex-col items-center gap-3 px-5 pb-10">
      <p className="text-sm font-medium text-muted-foreground">어디에서 쓰시나요?</p>
      <div role="tablist" aria-label="업종" className="flex gap-1 rounded-2xl bg-foreground/5 p-1">
        {INDUSTRY_TABS.map((t) => (
          <button key={t.value} type="button" role="tab" aria-selected={value === t.value}
            data-testid={`industry-tab-${t.value}`} onClick={() => onChange(t.value)}
            className={`rounded-xl px-5 py-2 text-sm font-medium transition-colors ${
              value === t.value ? 'bg-background shadow-sm' : 'text-muted-foreground hover:text-foreground'
            }`}>
            {t.label}
          </button>
        ))}
      </div>
    </div>
  );
}

function PlanCard({
  name, tagline, price, period, priceBadge, note, subnote, recommended = false, featured = false, highlight = false,
  features, button, buttonNote,
}: {
  name: string;
  tagline: string;
  price: string;
  period?: string;
  /** 가격 옆 작은 배지 ("2개월 무료") */
  priceBadge?: string;
  note?: string;
  /** 가격 아래 더 작은 안내 ("언제든 해지 가능") */
  subnote?: string;
  recommended?: boolean;
  /** 가장 강조하는 카드: 테두리를 바깥 그라데이션이 대신한다 */
  featured?: boolean;
  /** 기능 목록의 **굵게** 부분을 보라색으로도 강조 */
  highlight?: boolean;
  features: PlanFeature[];
  button: React.ReactNode;
  /** 버튼 아래 작은 안내 ("카드 등록 필요 없음") */
  buttonNote: string;
}) {
  return (
    <div className={`flex h-full flex-col gap-6 bg-background p-7 md:p-8 ${
      featured ? 'rounded-[calc(1.5rem-1.5px)]' : 'rounded-3xl border border-border'
    }`}>
      <div className="flex flex-col gap-1">
        <div className="flex items-center justify-between gap-2">
          <h3 className="text-xl font-semibold">{name}</h3>
          {recommended && (
            <span className="rounded-full bg-gradient-to-r from-violet-600 to-sky-500 px-2.5 py-0.5 text-xs font-medium text-white">추천</span>
          )}
        </div>
        <p className="text-sm text-muted-foreground">{tagline}</p>
      </div>
      <div className="flex flex-col gap-1">
        <p className="flex flex-wrap items-baseline gap-x-1.5">
          <span className="text-4xl font-semibold tracking-tight">{price}</span>
          {period && <span className="text-muted-foreground">{period}</span>}
          {priceBadge && (
            <span className="ml-1 self-center rounded-full bg-violet-500/10 px-2 py-0.5 text-xs font-medium text-violet-700 dark:text-violet-300">{priceBadge}</span>
          )}
        </p>
        {/* 비어 있어도 같은 높이를 차지해 세 카드의 목록 시작 위치를 맞춘다 */}
        <p className="min-h-5 text-sm text-muted-foreground">{note}</p>
        <p className="min-h-4 text-xs text-muted-foreground">{subnote}</p>
      </div>
      <ul className="flex flex-col gap-2.5">
        {features.map((f) => (
          <li key={f.label} className={`flex items-start gap-2 text-sm ${f.soon ? 'text-muted-foreground' : ''}`}>
            {f.soon
              ? <Clock className="mt-0.5 h-4 w-4 shrink-0 text-muted-foreground" />
              : <Check className="mt-0.5 h-4 w-4 shrink-0 text-violet-600" />}
            <span>
              {f.label.split(/\*\*(.+?)\*\*/).map((part, i) => (i % 2 === 1
                ? <strong key={i} className={`font-semibold ${highlight ? 'text-violet-700 dark:text-violet-300' : ''}`}>{part}</strong>
                : part))}
              {f.soon && (
                <span className="ml-1.5 whitespace-nowrap rounded-full bg-foreground/5 px-1.5 py-0.5 text-[11px] font-medium text-muted-foreground">준비 중</span>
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

function Section({ id, eyebrow, title, description, tinted = false, children }: {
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
    <section id={id} className={`scroll-mt-20 px-5 py-20 md:scroll-mt-24 md:px-8 md:py-28 ${tinted ? 'bg-foreground/[0.03]' : ''}`}>
      <div className="mx-auto flex max-w-6xl flex-col gap-12">
        <Reveal className="mx-auto flex max-w-2xl flex-col items-center gap-3 text-center">
          <p className="text-sm font-semibold text-violet-600">{eyebrow}</p>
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
function KeywordBand({ keywords }: { keywords: string[] }) {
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
                <span className="h-1 w-1 rounded-full bg-violet-400/60 dark:bg-violet-400/40" />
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
