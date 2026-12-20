import { Fragment } from 'react';
import { Link, Navigate, useLocation, useSearchParams } from 'react-router';
import { ArrowRight, Check, Gift, Scale, Smartphone } from 'lucide-react';
import { isLoggedIn } from '@/api/auth';
import { SceneAcademy } from '@/components/illustrations/scene-academy';
import { SceneStore } from '@/components/illustrations/scene-store';
import {
  AcademyKioskDemo, MiniClosingDemo, MiniCouponDemo, MiniKioskDemo, MiniMemberDemo, MiniOwnerDemo, MiniRecordDemo,
  MiniRewardDemo, StoreTodayDemo,
} from '@/components/landing/demos';
import {
  FaqSection, FinalCta, FlowSection, HeroActions, HeroTitle, LandingCard, LandingFooter, PricingSection, Section,
} from '@/components/landing/landing-blocks';
import { LandingHeader } from '@/components/landing/landing-header';
import { Reveal } from '@/components/landing/reveal';
import { CHOOSER_NAV, landingRedirect, type Tone, toneAt } from '@/lib/landing';
import { ACADEMY_FAQS, STORE_FAQS } from '@/lib/landingFaq';

// 처음 온 사람에게 보여 주는 첫 화면 (/). 짧은 소개 → 매장이에요 / 학원이에요 → 다른 점 3가지 → 한 달 흐름 →
// 계산은 법대로 → 누가 어떤 화면을 쓰나요 → 매장·학원 비교 → 요금(공통 항목만) → FAQ → 시작하기. 자세한 소개는 /store, /academy.
// 예전 주소 /?for=academy는 /academy로 바꿔 준다 (설계 ui-refresh 7.1)

const CHOICES = [
  {
    to: '/store',
    title: '매장이에요',
    sub: '카페·음식점·편의점 같은 알바 매장',
    points: ['근무표와 주휴 대상 표시', '휴대폰 출퇴근과 지각·조퇴 판정', '급여·임금명세서와 보상 쿠폰'],
    Scene: SceneStore,
    bg: 'bg-pal-yellow-soft',
    tone: 'store' as const,
    // 화면 조각 하나: 사장님의 오늘 출퇴근 현황 (휴대폰)
    demo: <StoreTodayDemo eager maxHeight={290} />,
  },
  {
    to: '/academy',
    title: '학원이에요',
    sub: '보습·예체능 학원과 공부방',
    points: ['입구 태블릿 출석(PIN)', '출석 포인트와 간식 쿠폰 교환', '반·시간표와 강사 근무·급여'],
    Scene: SceneAcademy,
    bg: 'bg-pal-sky-soft',
    tone: 'academy' as const,
    // 벽에 세로로 단 입구 태블릿 (좁은 칸에서도 글씨가 읽히게 세로형)
    demo: <AcademyKioskDemo eager portrait />,
  },
];

/**
 * 업종 카드 강조 색 (평평한 단색, 기존 팔레트 변수): 매장 = 노랑·주황(pal-yellow), 학원 = 하늘(pal-sky).
 * 평소 1.5px 업종 색 테두리(md 미만은 hover가 없어 한 단계 진하게) → hover·focus-visible에서 진한 업종 색 2px
 * (테두리 1.5px + 바깥 0.5px ring이라 내용이 밀리지 않는다), 살짝 위로 + 아래쪽 옅은 업종 색 그림자.
 * 움직임은 motion-safe에서만, 움직임 줄이기면 색만 바뀐다
 */
const CHOICE_CARD = [
  'group flex w-full flex-col gap-6 rounded-xl border-[1.5px] bg-muted p-5 md:p-6',
  'transition-[border-color,box-shadow,transform] duration-200',
  'hover:shadow-[0_14px_24px_-16px] hover:ring-[0.5px] focus-visible:shadow-[0_14px_24px_-16px] focus-visible:ring-[0.5px]',
  'focus-visible:outline-2 focus-visible:outline-solid focus-visible:outline-offset-4 motion-safe:hover:-translate-y-1 motion-safe:focus-visible:-translate-y-1',
].join(' ');
const CHOICE_ARROW = [
  'flex h-11 w-11 shrink-0 items-center justify-center rounded-full border-[1.5px]',
  'transition-[background-color,color,transform] duration-200',
  'motion-safe:group-hover:translate-x-1 motion-safe:group-focus-visible:translate-x-1',
].join(' ');
const CHOICE_TONE = {
  store: {
    card: 'border-pal-yellow/80 md:border-pal-yellow/45 hover:border-pal-yellow hover:ring-pal-yellow hover:shadow-pal-yellow/50 '
      + 'focus-visible:border-pal-yellow focus-visible:ring-pal-yellow focus-visible:shadow-pal-yellow/50 focus-visible:outline-pal-yellow',
    arrow: 'border-pal-yellow text-pal-yellow group-hover:bg-pal-yellow group-hover:text-neutral-900 '
      + 'group-focus-visible:bg-pal-yellow group-focus-visible:text-neutral-900',
  },
  academy: {
    card: 'border-pal-sky/80 md:border-pal-sky/45 hover:border-pal-sky hover:ring-pal-sky hover:shadow-pal-sky/50 '
      + 'focus-visible:border-pal-sky focus-visible:ring-pal-sky focus-visible:shadow-pal-sky/50 focus-visible:outline-pal-sky',
    arrow: 'border-pal-sky text-pal-sky group-hover:bg-pal-sky group-hover:text-white '
      + 'group-focus-visible:bg-pal-sky group-focus-visible:text-white',
  },
};

// 다른 점: 실제 있는 기능만. 비교는 "엑셀·메신저로 관리할 때"까지만 (다른 서비스 이름은 쓰지 않는다)
const DIFFERENCES = [
  {
    icon: Gift,
    tone: 'bg-pal-violet-soft text-accent-strong',
    title: '근태가 보상으로',
    body: '근무·출석 기록으로 보상 대상이 자동으로 계산되고, 확인하고 승인하면 쿠폰으로 지급돼요. 학원 학생은 정해 둔 출석 횟수를 채우면 포인트가 쌓여요.',
    before: '엑셀·메신저로 관리할 때는 기록을 모아 보상 대상을 직접 골라야 해요.',
  },
  {
    icon: Scale,
    tone: 'bg-pal-sky-soft text-pal-sky',
    title: '계산은 법 기준으로',
    body: '주휴 대상과 법정 휴게시간을 근무표에 자동으로 표시하고, 최저임금보다 낮은 시급은 월 마감 때 알려 줘요. 임금명세서는 법정 기재사항을 담아 만들어요.',
    before: '엑셀로 관리할 때는 주휴·휴게 기준을 매번 찾아봐야 해요.',
  },
  {
    icon: Smartphone,
    tone: 'bg-pal-mint-soft text-pal-mint',
    title: '가입·설치 부담 없이',
    body: '직원·강사는 앱 설치 없이 휴대폰 브라우저로 출퇴근하고, 학생은 계정 없이 출석 번호(PIN)만 눌러요.',
    before: '메신저로 관리할 때처럼 출퇴근 시각을 따로 보고하지 않아도 돼요.',
  },
];

const FLOW = [
  { title: '근무·출석', body: '직원은 휴대폰으로 출퇴근하고, 학생은 입구 태블릿에 번호를 눌러요.', demo: <MiniRecordDemo /> },
  { title: '월 마감', body: '한 달 기록을 확인하고 마감하면 그 달 근태가 확정돼요.', demo: <MiniClosingDemo /> },
  { title: '보상 계산', body: '정해 둔 규칙으로 보상 대상이 계산돼요.', demo: <MiniRewardDemo /> },
  { title: '쿠폰 지급', body: '확인하고 지급하면 직원 쿠폰함에 바로 들어가요.', demo: <MiniCouponDemo /> },
];

type Has = 'yes' | 'no' | 'soon';
type Group = 'common' | 'store' | 'academy';
// 그룹 띠·업종 전용 줄 색: 매장은 옅은 노랑, 학원은 옅은 하늘 (업종 카드와 같은 색)
const GROUP_STYLE: Record<Group, { band: string; row: string }> = {
  common: { band: 'bg-pal-violet-soft', row: 'text-sm' },
  store: { band: 'bg-pal-yellow-soft', row: 'bg-pal-yellow-soft/40' },
  academy: { band: 'bg-pal-sky-soft', row: 'bg-pal-sky-soft/40' },
};
// 작은 보라 "학원 전용" 배지를 붙이는 줄
const ACADEMY_ONLY_BADGE = new Set(['입구 태블릿 출석 (PIN)', '학생 포인트 · 교환']);
const COMPARE: { key: Group; group: string; rows: [string, Has, Has][] }[] = [
  {
    key: 'common',
    group: '공통',
    rows: [
      ['근무표 · 주휴 대상 표시', 'yes', 'yes'],
      ['출퇴근 · 지각·조퇴 판정', 'yes', 'yes'],
      ['출퇴근 수정 요청·승인', 'yes', 'yes'],
      ['근무 교대·대타 요청', 'yes', 'yes'],
      ['월 근태 마감', 'yes', 'yes'],
      ['급여 계산 · 임금명세서', 'yes', 'yes'],
      ['보상 규칙 · 쿠폰', 'yes', 'yes'],
      ['근태 엑셀 내보내기', 'soon', 'soon'],
    ],
  },
  { key: 'store', group: '매장만', rows: [['위치 출근 인증', 'soon', 'no']] },
  {
    key: 'academy',
    group: '학원만',
    rows: [
      ['입구 태블릿 출석 (PIN)', 'no', 'yes'],
      ['학생 포인트 · 교환', 'no', 'yes'],
      ['반·시간표 · 휴원일', 'no', 'yes'],
      ['학생 월 마감 · 개근 포인트', 'no', 'yes'],
      ['학부모 조회·알림', 'no', 'soon'],
      ['학생 본인 계정', 'no', 'soon'],
    ],
  },
];

// 실제 기능만, 과장 없이 (4대보험은 근사치라고 밝힌다. 신고를 대신하지 않는다)
const LAW = [
  { title: '주휴수당', body: '휴게를 뺀 주 실근무가 15시간 이상이면 주휴 대상으로 표시하고 급여에 주휴수당을 계산해요.' },
  { title: '휴게시간', body: '근무 4시간 이상이면 30분, 8시간 이상이면 1시간 이상 휴게를 근무표에서 안내해요.' },
  { title: '최저임금', body: '월 마감 때 최저임금보다 낮은 시급이 있으면 알려 줘요.' },
  { title: '4대보험 · 3.3%', body: '직원별로 공제 방식을 골라요. 4대보험은 근사치로 계산해요.' },
  { title: '임금명세서', body: '근로기준법 제48조 제2항·시행령 제27조의2의 기재사항을 담아 만들어요.' },
  { title: '마감 기록 잠금', body: '마감한 달의 근태는 고칠 수 없고, 보상과 급여는 마감된 기록으로 계산해요.' },
];

const ROLES = [
  { who: '사장님·원장님', where: '관리 화면', body: '근무표, 출퇴근 현황, 급여, 쿠폰과 보상 규칙을 관리해요. 학원은 학생·반·포인트도.', demo: <MiniOwnerDemo /> },
  { who: '직원·강사', where: '휴대폰', body: '앱 설치 없이 휴대폰 브라우저로 출퇴근하고 근무·쿠폰·명세서를 봐요.', demo: <MiniMemberDemo /> },
  { who: '학생', where: '입구 태블릿', body: '계정 없이 출석 번호(PIN)만 눌러 등원·하원하고 받은 포인트를 봐요.', demo: <MiniKioskDemo /> },
];

const FAQ_PICK = [
  STORE_FAQS.find((f) => f.q.startsWith('직원도 따로 가입')),
  ACADEMY_FAQS.find((f) => f.q.startsWith('학생도 가입')),
  ACADEMY_FAQS.find((f) => f.q.startsWith('학원과 알바 매장을 함께')),
  STORE_FAQS.find((f) => f.q.startsWith('쿠폰 비용')),
  STORE_FAQS.find((f) => f.q.startsWith('근무 기록은 나중에')),
].filter((f) => f !== undefined);

export default function LandingPage() {
  const [searchParams] = useSearchParams();
  const { hash } = useLocation();
  const loggedIn = isLoggedIn();
  const redirect = landingRedirect(searchParams.get('for'));
  if (redirect) return <Navigate to={{ pathname: redirect, hash }} replace />;

  // 첫 화면 다음 섹션. 배경은 목록 순서로 자동 배정 (lib/landing toneAt: 색 섹션과 흰 섹션을 번갈아, 색은 보라 → 하늘 → 민트)
  const sections: { key: string; node: (tone: Tone) => React.ReactNode }[] = [
    // c. HR Reward가 다른 점 3가지
    { key: 'why', node: (tone) => (
      <Section id="why" eyebrow="다른 점" title="HR Reward가 다른 점" tone={tone}>
        <ul className="grid gap-5 md:grid-cols-3 md:gap-6">
          {DIFFERENCES.map((d, i) => (
            <li key={d.title} className="min-w-0">
              <Reveal delay={i * 100} className="h-full">
                <LandingCard className="flex h-full flex-col gap-4">
                  <span className={`flex h-11 w-11 items-center justify-center rounded-full ${d.tone}`}>
                    <d.icon className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
                  </span>
                  <h3 className="text-xl font-bold tracking-tight">{d.title}</h3>
                  <p className="text-muted-foreground">{d.body}</p>
                  <p className="mt-auto border-t border-border pt-4 text-sm text-muted-foreground">{d.before}</p>
                </LandingCard>
              </Reveal>
            </li>
          ))}
        </ul>
      </Section>
    ) },
    // d. 한 달 흐름 + 단계별 작은 예시 화면
    { key: 'flow', node: (tone) => (
      <FlowSection steps={FLOW} tone={tone} />
    ) },
    // e. 계산은 법대로
    { key: 'law', node: (tone) => (
      <Section id="law" eyebrow="법정 기준" title="계산은 법대로" tone={tone}
        description="자주 헷갈리는 근로기준법 항목을 기능에 넣었어요. 4대보험·세금 신고를 대신하지는 않아요.">
        <ol className="grid gap-x-8 gap-y-10 sm:grid-cols-2 lg:grid-cols-3">
          {LAW.map((l, i) => (
            <li key={l.title}>
              <Reveal delay={(i % 3) * 100} className="flex flex-col gap-3 border-t border-border pt-5">
                <h3 className="text-xl font-bold tracking-tight">{l.title}</h3>
                <p className="text-muted-foreground">{l.body}</p>
              </Reveal>
            </li>
          ))}
        </ol>
      </Section>
    ) },
    // f. 누가 어떤 화면을 쓰나요
    { key: 'roles', node: (tone) => (
      <Section id="roles" eyebrow="화면" title="누가 어떤 화면을 쓰나요" tone={tone}>
        <ul className="grid gap-5 md:grid-cols-3 md:gap-6">
          {ROLES.map((r) => (
            <li key={r.who} className="min-w-0">
              <Reveal className="h-full">
                <LandingCard className="flex h-full flex-col gap-4">
                  <p className="text-sm text-muted-foreground">{r.where}</p>
                  <h3 className="-mt-2 text-2xl font-bold tracking-tight">{r.who}</h3>
                  <p className="text-muted-foreground">{r.body}</p>
                  <div className="mt-auto flex min-w-0 justify-start pt-2">{r.demo}</div>
                </LandingCard>
              </Reveal>
            </li>
          ))}
        </ul>
      </Section>
    ) },
    // g. 매장 vs 학원 비교: 둥근 카드 안의 표. 좁은 화면에서도 두 열 체크가 한 줄에 들어오게 열 너비를 좁힌다
    { key: 'compare', node: (tone) => (
      <Section id="compare" eyebrow="기능 비교" title="매장과 학원, 이렇게 달라요" tone={tone}>
        <Reveal>
          <LandingCard padded={false} className="overflow-hidden">
            <table className="w-full border-collapse text-left">
              <caption className="sr-only">매장과 학원 기능 비교. 준비 중은 아직 쓸 수 없는 기능</caption>
              <thead>
                <tr className="border-b border-border">
                  <th scope="col" className="px-4 py-4 font-semibold sm:px-6">기능</th>
                  <th scope="col" className="w-20 px-1 py-4 text-center sm:w-28">
                    <span className="whitespace-nowrap rounded-md bg-pal-yellow-soft px-1.5 py-1 text-xs font-semibold sm:px-2.5 sm:text-sm">알바 매장</span>
                  </th>
                  <th scope="col" className="w-20 px-1 py-4 text-center sm:w-28">
                    <span className="whitespace-nowrap rounded-md bg-pal-sky-soft px-1.5 py-1 text-xs font-semibold sm:px-2.5 sm:text-sm">학원</span>
                  </th>
                </tr>
              </thead>
              {COMPARE.map((g) => (
                <tbody key={g.group} data-group={g.key}>
                  <tr>
                    <th scope="rowgroup" colSpan={3} className={`px-4 py-2 text-xs font-semibold text-muted-foreground sm:px-6 ${GROUP_STYLE[g.key].band}`}>
                      {g.group}
                    </th>
                  </tr>
                  {g.rows.map(([label, store, academy]) => (
                    <tr key={label} className={`border-b border-border last:border-b-0 ${GROUP_STYLE[g.key].row}`}>
                      <th scope="row" className={`px-4 sm:px-6 ${g.key === 'common' ? 'py-2 font-normal' : 'py-3 font-semibold'}`}>
                        {label}
                        {ACADEMY_ONLY_BADGE.has(label) && (
                          <span className="ml-2 inline-block whitespace-nowrap rounded-md bg-pal-violet-soft px-1.5 py-0.5 align-middle text-[11px] font-medium text-accent-strong">
                            학원 전용
                          </span>
                        )}
                      </th>
                      <td className="px-1 text-center"><HasMark has={store} /></td>
                      <td className="px-1 text-center"><HasMark has={academy} /></td>
                    </tr>
                  ))}
                </tbody>
              ))}
            </table>
          </LandingCard>
        </Reveal>
      </Section>
    ) },
    // h. 요금(/store·/academy와 같은 카드, 두 업종 공통 항목만). 흰 배경 차례라 추천 카드 보라 테두리가 잘 보인다
    { key: 'pricing', node: (tone) => (
      <PricingSection loggedIn={loggedIn} common tone={tone} footer={(
        <p className="flex flex-wrap gap-x-6 gap-y-2">
          <Link to="/store#pricing" className="font-medium text-accent-strong hover:underline">매장 요금 자세히</Link>
          <Link to="/academy#pricing" className="font-medium text-accent-strong hover:underline">학원 요금 자세히</Link>
        </p>
      )} />
    ) },
    // i. FAQ
    { key: 'faq', node: (tone) => (
      <FaqSection faqs={FAQ_PICK} tone={tone} />
    ) },
  ];

  return (
    <div className="min-h-[100dvh] overflow-x-clip font-geist">
      <LandingHeader loggedIn={loggedIn} nav={CHOOSER_NAV} />
      <main>
        {/* a·b. 소개(무엇을 하는 서비스인지) + 업종 카드. 흰 섹션이라 카드 바탕은 옅은 회색 */}
        <section className="px-5 pt-24 pb-24 md:px-8 md:pt-28 md:pb-32">
          <div className="mx-auto flex max-w-6xl flex-col gap-10">
            <div className="flex flex-col items-start gap-5">
              <HeroTitle light="일한 만큼," strong="제대로 보상받는 일터" />
              <p className="max-w-2xl text-base text-muted-foreground sm:text-lg">
                알바 매장과 학원을 위한 근무표·출퇴근·급여·보상 관리 서비스예요.
                성실하게 일한 기록이 보상으로 돌아가는 일터를 만들어요.
              </p>
              <HeroActions loggedIn={loggedIn} />
            </div>

            <p className="-mb-4 text-lg font-semibold tracking-tight">
              어떤 곳에서 쓰시나요? <span className="font-normal text-muted-foreground">고르면 맞는 기능을 보여 드려요.</span>
            </p>

            <ul className="grid gap-5 md:grid-cols-2">
              {CHOICES.map(({ Scene, ...c }) => (
                <li key={c.to} className="flex">
                  {/* 카드 전체가 링크 하나 (안쪽에 다른 링크·버튼 없음). 이름은 제목, 설명은 한 줄 소개 */}
                  <Link to={c.to} data-testid="industry-choice" data-tone={c.tone}
                    aria-labelledby={`choice-${c.tone}-title`} aria-describedby={`choice-${c.tone}-sub`}
                    className={`${CHOICE_CARD} ${CHOICE_TONE[c.tone].card}`}>
                    {/* lg(1024px) 이상: 왼쪽 사물 그림(약 55%) | 오른쪽 화면 조각(약 45%), 겹치지 않게. 두 카드 높이를 맞추려고 칸 높이 고정.
                        lg 미만: 그림만 */}
                    <div className={`grid items-center gap-4 rounded-lg p-4 lg:h-[21rem] lg:grid-cols-[minmax(0,55fr)_minmax(0,45fr)] ${c.bg}`}>
                      <Scene className="h-auto w-full text-foreground/70" />
                      <div className="hidden min-w-0 lg:block">{c.demo}</div>
                    </div>
                    <div className="flex items-end justify-between gap-3">
                      <div className="flex flex-col gap-1">
                        <h2 id={`choice-${c.tone}-title`} className="text-2xl font-bold tracking-tight md:text-3xl">{c.title}</h2>
                        <p id={`choice-${c.tone}-sub`} className="text-muted-foreground">{c.sub}</p>
                      </div>
                      {/* 화살표 원: 늘 보이고(모바일 포함), hover·포커스에서 업종 색으로 채워지며 오른쪽으로 4px */}
                      <span aria-hidden="true" data-testid="choice-arrow"
                        className={`${CHOICE_ARROW} ${CHOICE_TONE[c.tone].arrow}`}>
                        <ArrowRight className="h-5 w-5" />
                      </span>
                    </div>
                    <ul className="flex flex-col gap-1.5 border-t border-border pt-4 text-sm">
                      {c.points.map((p) => (
                        <li key={p} className="flex items-start gap-2">
                          <Check className="mt-0.5 h-4 w-4 shrink-0 text-muted-foreground" aria-hidden="true" /> {p}
                        </li>
                      ))}
                    </ul>
                  </Link>
                </li>
              ))}
            </ul>
          </div>
        </section>

        {sections.map(({ key, node }, n) => <Fragment key={key}>{node(toneAt(n))}</Fragment>)}

        <FinalCta loggedIn={loggedIn} title={<>성실한 사람이 오래 머무는 일터,<br />오늘 시작해 보세요</>}
          body="매장이나 학원을 만들고 초대 코드로 함께 일할 사람을 초대하면 바로 쓸 수 있어요." />
      </main>
      <LandingFooter loggedIn={loggedIn} nav={[]} />
    </div>
  );
}

/** 지원: 작은 초록 원 + 체크, 없음: 옅은 "—", 준비 중: 회색 칩 */
function HasMark({ has }: { has: Has }) {
  if (has === 'yes') {
    return (
      <span role="img" aria-label="지원" className="mx-auto inline-flex h-5 w-5 items-center justify-center rounded-full bg-ok-soft text-ok">
        <Check className="h-3 w-3" strokeWidth={3} aria-hidden="true" />
      </span>
    );
  }
  if (has === 'soon') return <span className="whitespace-nowrap rounded-md border border-border px-1.5 py-0.5 text-xs text-muted-foreground">준비 중</span>;
  return <span role="img" aria-label="없음" className="text-muted-foreground/40">—</span>;
}
