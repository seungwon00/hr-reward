import { createContext, useContext, useEffect, useState } from 'react';
import { Check, Delete } from 'lucide-react';
import {
  DEMO_CLOSING, DEMO_EXCHANGE_ITEM, DEMO_HOURLY_WAGE, DEMO_MEMBER, DEMO_PAYSLIP, DEMO_REWARD, DEMO_RULE, DEMO_SCHEDULE,
  DEMO_STAFF_PAY, DEMO_STUDENT, DEMO_TEACHER,
  DEMO_WEEK, won,
} from '@/lib/landingDemo';
import { useDemoSteps, useNearViewport } from '@/lib/useDemoSteps';

// 랜딩의 예시 화면. 실제 앱 화면을 단순하게 옮긴 HTML이고 숫자는 lib/landingDemo(실제 계산 함수)에서 온다.
// 기기 틀은 1px 선 + 옅은 그림자만 (화면 내용이 눈에 띄게). 화면 안은 장식(aria-hidden, inert)이고
// 아래 작은 회색 캡션("예시 화면 · …")과 본문 글자가 설명을 맡는다

type Kind = 'phone' | 'tablet' | 'kiosk' | 'portrait' | 'panel';

/**
 * 설계 크기(px). 이 너비로 그리고 자리 너비에 맞춰 비율로 줄인다 (글자가 넘치지 않게).
 * auto: 높이를 내용에 맞추고 h를 넘으면 아래를 잘라 흐리게 끝낸다 (빈 아래 공간이 생기지 않게)
 */
const SIZE: Record<Kind, { w: number; h: number; auto: boolean; radius: string }> = {
  phone: { w: 240, h: 420, auto: true, radius: 'rounded-[2rem]' },
  // 관리자 태블릿·웹 화면도 휴대폰과 같은 규칙 (근무표·시간표 아래가 비지 않게)
  tablet: { w: 540, h: 360, auto: true, radius: 'rounded-2xl' },
  // 입구 태블릿: 번호판 ↔ 등원 결과로 화면이 바뀌어도 크기가 흔들리지 않게 높이 고정
  kiosk: { w: 540, h: 360, auto: false, radius: 'rounded-2xl' },
  // 벽에 세로로 단 입구 태블릿
  portrait: { w: 300, h: 400, auto: false, radius: 'rounded-2xl' },
  panel: { w: 280, h: 300, auto: true, radius: 'rounded-xl' },
};

/** 휴대폰 예시 화면을 원래 크기보다 키울 배율 (넓은 자리, 예: 기능 블록). 1이면 그대로 */
const PhoneZoom = createContext(1);

/** 이 안의 휴대폰 예시 화면을 zoom배까지 키운다 (자리가 좁으면 그만큼만) */
export function DemoZoom({ zoom, children }: { zoom: number; children: React.ReactNode }) {
  return <PhoneZoom.Provider value={zoom}>{children}</PhoneZoom.Provider>;
}

/** md(768px) 미만인지. matchMedia가 없으면(서버 렌더·테스트) 넓은 화면으로 본다 */
function useNarrowScreen() {
  const query = '(max-width: 767.98px)';
  const [narrow, setNarrow] = useState(() => typeof window !== 'undefined' && !!window.matchMedia?.(query).matches);
  useEffect(() => {
    if (typeof window === 'undefined' || !window.matchMedia) return;
    const mq = window.matchMedia(query);
    const update = () => setNarrow(mq.matches);
    update();
    mq.addEventListener('change', update);
    return () => mq.removeEventListener('change', update);
  }, []);
  return narrow;
}

/** 예시 화면 틀. eager가 아니면 화면 가까이 왔을 때 내용을 그린다 */
export function Device({ kind, caption, eager = false, maxHeight, crop, className = '', children }: {
  kind: Kind;
  caption: string;
  eager?: boolean;
  /** 휴대폰·패널의 최대 높이(설계 px). 넘으면 아래를 흐리게 자른다 */
  maxHeight?: number;
  /**
   * 표형 예시(근무표·시간표·근태 마감): md 미만에서는 통째로 줄이지 않고 원래 글씨 크기로
   * 앞쪽 3열 정도(이 너비, 설계 px)만 보여 주고 오른쪽 끝을 흐리게 자른다
   */
  crop?: number;
  className?: string;
  children: React.ReactNode;
}) {
  const size = SIZE[kind];
  const phoneZoom = useContext(PhoneZoom);
  const zoom = kind === 'phone' ? phoneZoom : 1;
  const cropping = useNarrowScreen() && crop !== undefined;
  const max = maxHeight ?? size.h;
  const { ref, near } = useNearViewport<HTMLDivElement>(eager);
  const [box, setBox] = useState<HTMLDivElement | null>(null);
  const [content, setContent] = useState<HTMLDivElement | null>(null);
  const [scale, setScale] = useState(1);
  // 내용 높이 (재기 전·서버 렌더에서는 최대 높이로 둔다)
  const [contentHeight, setContentHeight] = useState(max);

  useEffect(() => {
    if (!box || typeof ResizeObserver === 'undefined') return;
    // 2px: 테두리·그림자가 잘리지 않게 둔 여백(p-px)
    const update = () => setScale(cropping ? 1 : Math.min(zoom, (box.clientWidth - 2) / size.w) || 1);
    update();
    const observer = new ResizeObserver(update);
    observer.observe(box);
    return () => observer.disconnect();
  }, [box, size.w, zoom, cropping]);

  useEffect(() => {
    if (!size.auto || !content || typeof ResizeObserver === 'undefined') return;
    const update = () => setContentHeight(content.offsetHeight || max);
    update();
    const observer = new ResizeObserver(update);
    observer.observe(content);
    return () => observer.disconnect();
  }, [content, max, size.auto]);

  const height = size.auto ? Math.min(contentHeight, max) : size.h;
  const clipped = size.auto && contentHeight > max;

  return (
    // min-w-0: 그리드·플렉스 안에서 설계 크기만큼 칸이 늘어나지 않게. 줄인 뒤 남는 레이아웃 너비는 잘라 낸다
    <figure className={`flex w-full min-w-0 flex-col items-center gap-2 ${className}`} data-testid="demo">
      <div ref={setBox} className="w-full min-w-0" style={{ maxWidth: (cropping ? crop : size.w * zoom) + 2 }}>
        <div data-cropped={cropping || undefined} className={`overflow-hidden p-px ${cropping ? 'fade-right' : ''}`} style={{ height: height * scale + 2 }}>
          <div ref={ref} aria-hidden="true" inert data-device={kind}
            style={{ width: size.w, height, transform: scale !== 1 ? `scale(${scale})` : undefined, transformOrigin: 'top left' }}
            className={`${size.radius} select-none overflow-hidden border border-border bg-background text-foreground shadow-sm`}>
            {/* 흐림은 틀 높이의 층에, 높이는 그 안의 내용에서 잰다 (흐림이 높이를 바꾸지 않게) */}
            <div className={`h-full overflow-hidden ${clipped ? 'fade-bottom' : ''}`}>
              <div ref={setContent} className={size.auto ? '' : 'h-full'}>
                {near && children}
              </div>
            </div>
          </div>
        </div>
      </div>
      <figcaption className="text-xs text-muted-foreground">예시 화면 · {caption}</figcaption>
    </figure>
  );
}

type TagTone = 'ok' | 'warn' | 'bad' | 'working' | 'idle';

/** 상태 칩 색: 완료=초록, 지각·조퇴=주황, 결근(미등원)=빨강, 근무 중=보라, 출근 전=회색 (앱 칩과 같은 기준, 색 + 글자) */
const TAG_TONE: Record<TagTone, string> = {
  ok: 'bg-ok-soft text-ok',
  warn: 'bg-warn-soft text-warn',
  bad: 'bg-bad-soft text-bad',
  working: 'bg-pal-violet-soft text-accent-strong',
  idle: 'bg-foreground/[0.05] text-muted-foreground',
};

const TONE_OF: Record<string, TagTone> = {
  '근무 중': 'working', 출근: 'ok', 퇴근: 'ok', 출석: 'ok', 주휴: 'ok', '주휴 대상': 'ok', 대상: 'ok', 지급함: 'ok',
  지각: 'warn', 조퇴: 'warn', '수정 요청': 'warn',
  결근: 'bad', 미등원: 'bad',
  '출근 전': 'idle', '아직 안 옴': 'idle', '대상 아님': 'idle',
};

const Tag = ({ children, tone }: { children: string; tone?: TagTone }) => (
  <span className={`shrink-0 rounded-md px-1.5 py-0.5 text-[10px] font-semibold leading-none ${TAG_TONE[tone ?? TONE_OF[children] ?? 'idle']}`}>
    {children}
  </span>
);

const Num = ({ label, value, unit, accent = false }: { label: string; value: number | string; unit?: string; accent?: boolean }) => (
  <div className="flex flex-col gap-0.5 rounded-lg border border-border px-2 py-1.5">
    <span className="text-[10px] text-muted-foreground">{label}</span>
    <span className={`text-lg font-semibold leading-none tabular-nums ${accent ? 'text-accent-strong' : ''}`}>
      {value}{unit && <span className="ml-0.5 text-[10px] font-normal text-muted-foreground">{unit}</span>}
    </span>
  </div>
);

const Screen = ({ title, sub, children }: { title: string; sub?: string; children: React.ReactNode }) => (
  <div className="flex h-full flex-col gap-3 p-4 text-[11px]">
    <div className="flex items-baseline gap-2">
      <p className="text-sm font-semibold tracking-tight">{title}</p>
      {sub && <p className="text-[10px] text-muted-foreground">{sub}</p>}
    </div>
    {children}
  </div>
);

// ---------------- 알바 매장 ----------------

const TODAY_STEPS = [1600, 1600, 1600, 2600];

/** 사장님 휴대폰: 오늘 출퇴근 현황. 직원이 출근할 때마다 숫자가 바뀐다 */
export function StoreTodayDemo({ eager = false, maxHeight }: { eager?: boolean; maxHeight?: number }) {
  const { ref, step } = useDemoSteps<HTMLDivElement>(TODAY_STEPS);
  const rows = [
    { name: '직원 A', time: '08:56 출근', tag: '근무 중', at: 0 },
    { name: '직원 B', time: '09:12 출근', tag: '지각', at: 1, before: '일정 09:00' },
    { name: '직원 C', time: '08:59 출근', tag: '근무 중', at: 2, before: '일정 09:00' },
    { name: '직원 D', time: '일정 18:00', tag: '출근 전', at: 99 },
  ];
  const worked = rows.filter((r) => r.at <= step).length;
  return (
    <Device kind="phone" caption="사장님의 오늘 출퇴근 현황" eager={eager} maxHeight={maxHeight}>
      <div ref={ref} className="h-full">
        <Screen title="오늘" sub="출퇴근 현황">
          <div className="grid grid-cols-3 gap-1.5">
            <Num label="출근" value={worked} unit="명" accent />
            <Num label="지각" value={step >= 1 ? 1 : 0} unit="명" />
            <Num label="승인 대기" value={step >= 3 ? 1 : 0} unit="건" />
          </div>
          <ul className="flex flex-col divide-y divide-border">
            {rows.map((r) => {
              const done = r.at <= step;
              return (
                <li key={r.name} className={`flex items-center gap-2 py-2 transition-colors duration-500 ${done && r.at === step ? 'bg-accent-soft/60' : ''}`}>
                  <div className="flex min-w-0 flex-col">
                    <span className="font-medium">{r.name}</span>
                    <span className="text-[10px] text-muted-foreground">{done ? r.time : r.before ?? r.time}</span>
                  </div>
                  <span className="ml-auto flex gap-1">
                    {r.name === '직원 A' && step >= 3 && <Tag>수정 요청</Tag>}
                    <Tag>{done ? r.tag : '출근 전'}</Tag>
                  </span>
                </li>
              );
            })}
          </ul>
        </Screen>
      </div>
    </Device>
  );
}

// 좁은 화면에서 보여 줄 너비(설계 px): 안쪽 여백 + 이름 칸 + 요일 3칸 + 다음 칸 반쯤(흐리게)
const SCHEDULE_CROP = 270;
const TIMETABLE_CROP = 340;
const CLOSING_CROP = 230;

/** 사장님 태블릿: 주간 근무표 (합계·주휴 대상은 실제 판정 함수) */
export function StoreScheduleDemo({ eager = false }: { eager?: boolean }) {
  return (
    <Device kind="tablet" caption="주간 근무표" eager={eager} crop={SCHEDULE_CROP}>
      <Screen title="근무표" sub="12월 3주">
        <div className="grid grid-cols-[3.5rem_repeat(7,minmax(0,1fr))_3.5rem] items-center gap-1 text-center">
          <span />
          {DEMO_WEEK.map((d) => <span key={d} className="text-[10px] text-muted-foreground">{d}</span>)}
          <span className="text-[10px] text-muted-foreground">합계</span>
          {DEMO_SCHEDULE.map((row) => (
            <div key={row.name} className="contents">
              <span className="text-left font-medium">{row.name}</span>
              {row.shifts.map((s, i) => (
                <span key={i} className={`flex h-9 flex-col justify-center rounded-md text-[10px] leading-tight ${
                  s ? 'bg-foreground/[0.06] font-medium' : 'border border-dashed border-border'}`}>
                  {s && <>{s.start.slice(0, 2)}<span className="text-[9px] font-normal text-muted-foreground">~{s.end.slice(0, 2)}시</span></>}
                </span>
              ))}
              <span className="flex flex-col items-center gap-0.5">
                <span className="font-semibold tabular-nums">{row.weeklyLabel}</span>
                {row.eligible && <Tag>주휴</Tag>}
              </span>
            </div>
          ))}
        </div>
      </Screen>
    </Device>
  );
}

const CLOCK_STEPS = [1800, 2800];

/** 직원 휴대폰: 출근하기 → 근무 중 */
export function StoreClockInDemo({ eager = false }: { eager?: boolean }) {
  const { ref, step } = useDemoSteps<HTMLDivElement>(CLOCK_STEPS);
  const working = step === 1;
  return (
    <Device kind="phone" caption="직원의 출근 화면" eager={eager}>
      <div ref={ref} className="h-full">
        <Screen title="내 근무">
          <div className="flex flex-col gap-0.5">
            <span className="text-[10px] text-muted-foreground">오늘 일정</span>
            <span className="text-xl font-semibold tabular-nums tracking-tight">{DEMO_MEMBER.today}</span>
            <span className="text-[10px] text-muted-foreground">{DEMO_MEMBER.breakLabel}</span>
          </div>
          <div className={`rounded-xl px-3 py-3 text-center text-sm font-semibold transition-colors duration-500 ${
            working ? 'bg-pal-violet-soft text-accent-strong' : 'bg-accent-strong text-accent-strong-foreground'}`}>
            {working ? '근무 중 · 09:00 출근' : '출근하기'}
          </div>
          <div className="mt-auto flex items-center justify-between rounded-xl border border-border px-3 py-2.5">
            <div className="flex flex-col">
              <span className="text-[10px] text-muted-foreground">이번 주 근무</span>
              <span className="text-base font-semibold tabular-nums">{DEMO_MEMBER.weeklyLabel}</span>
            </div>
            {DEMO_MEMBER.eligible && <Tag>주휴 대상</Tag>}
          </div>
        </Screen>
      </div>
    </Device>
  );
}

/** 직원 휴대폰: 임금명세서 (기본급 + 주휴수당) */
export function StorePayslipDemo({ eager = false }: { eager?: boolean }) {
  const p = DEMO_PAYSLIP;
  const row = (label: string, calc: string, value: number) => (
    <div className="flex flex-col gap-0.5 border-b border-border pb-2">
      <div className="flex justify-between font-medium"><span>{label}</span><span className="tabular-nums">{won(value)}</span></div>
      <span className="text-[10px] text-muted-foreground">{calc}</span>
    </div>
  );
  return (
    <Device kind="phone" caption="직원의 임금명세서" eager={eager}>
      <Screen title="임금명세서" sub={`12월 · ${p.name}`}>
        {row('기본급', `${p.baseHours}시간 × ${won(DEMO_HOURLY_WAGE)}`, p.basePay)}
        {row('주휴수당', `${p.holidayHours}시간 × ${won(DEMO_HOURLY_WAGE)}`, p.holidayPay)}
        <div className="flex items-baseline justify-between">
          <span className="text-muted-foreground">지급 합계</span>
          <span className="text-lg font-semibold tabular-nums text-accent-strong">{won(p.total)}</span>
        </div>
        <div className="mt-auto rounded-xl border border-border py-2.5 text-center font-medium">PDF 저장</div>
      </Screen>
    </Device>
  );
}

/** 직원 휴대폰: 쿠폰함 */
export function StoreCouponsDemo({ eager = false }: { eager?: boolean }) {
  const coupons = [
    { name: '음료 1잔 무료', from: '사장님 지급 · 개근 보상', code: 'ABCDE-23456', left: '3일 남음' },
    { name: '식사 1회', from: '사장님 지급', code: 'FGHJK-34567', left: '12월 31일까지' },
  ];
  return (
    <Device kind="phone" caption="직원의 쿠폰함" eager={eager}>
      <Screen title="내 쿠폰" sub="사용 가능 2장">
        {coupons.map((c) => (
          <div key={c.code} className="flex flex-col gap-1.5 rounded-xl border border-border p-3">
            <span className="text-sm font-semibold">{c.name}</span>
            <span className="text-[10px] text-muted-foreground">{c.from}</span>
            <span className="font-mono text-sm font-semibold tracking-wider">{c.code}</span>
            <span className="text-[10px] text-muted-foreground">{c.left}</span>
          </div>
        ))}
      </Screen>
    </Device>
  );
}

const REWARD_STEPS = [2000, 2800];

/** 사장님 태블릿: 월 마감 때 보상 대상 계산 → 승인하면 쿠폰 지급 */
export function StoreRewardDemo({ eager = false }: { eager?: boolean }) {
  const { ref, step } = useDemoSteps<HTMLDivElement>(REWARD_STEPS);
  const r = DEMO_REWARD;
  const approved = step === 1;
  return (
    <Device kind="tablet" caption="월 마감 보상 대상" eager={eager}>
      <div ref={ref} className="h-full">
        <Screen title="12월 보상 대상" sub={`누적 근무 ${r.thresholdHours}시간 → ${r.coupon}`}>
          <ul className="flex flex-col divide-y divide-border rounded-xl border border-border px-3">
            {r.rows.map((row) => (
              <li key={row.name} className="flex items-center gap-3 py-2.5">
                <span className="w-14 font-medium">{row.name}</span>
                <span className="tabular-nums text-muted-foreground">누적 {row.monthlyHours}시간</span>
                <span className="ml-auto">
                  {row.eligible ? <Tag>{approved ? '지급함' : '대상'}</Tag> : <Tag>대상 아님</Tag>}
                </span>
              </li>
            ))}
          </ul>
          <div className={`mt-auto self-end rounded-lg px-4 py-2 text-xs font-semibold transition-colors duration-500 ${
            approved ? 'border border-border text-muted-foreground' : 'bg-accent-strong text-accent-strong-foreground'}`}>
            {approved ? `${r.rows.filter((x) => x.eligible).length}명에게 지급했어요` : '확인하고 지급'}
          </div>
        </Screen>
      </div>
    </Device>
  );
}

// ---------------- 학원 ----------------

const KIOSK_STEPS = [1200, 450, 450, 450, 700, 3200];
const KEYS = ['1', '2', '3', '4', '5', '6', '7', '8', '9', '', '0', 'del'];

/** 입구 태블릿: PIN 4자리를 누르면 등원 결과와 포인트 */
export function AcademyKioskDemo({ eager = false, portrait = false }: { eager?: boolean; portrait?: boolean }) {
  const { ref, step } = useDemoSteps<HTMLDivElement>(KIOSK_STEPS);
  const s = DEMO_STUDENT;
  const typed = Math.min(step, 4);
  const pressing = step >= 1 && step <= 4 ? s.pin[step - 1] : null;
  return (
    <Device kind={portrait ? 'portrait' : 'kiosk'} caption="학원 입구 태블릿" eager={eager}>
      <div ref={ref} className="h-full">
        {step < KIOSK_STEPS.length - 1 ? (
          <div className={`grid h-full items-center gap-4 p-5 ${portrait ? 'grid-rows-[auto_1fr] content-center' : 'grid-cols-2'}`}>
            <div className="flex flex-col items-center gap-3">
              <p className="text-base font-semibold tracking-tight">출석 번호를 눌러 주세요</p>
              <div className="flex gap-2">
                {[0, 1, 2, 3].map((i) => (
                  <span key={i} className={`h-3 w-3 rounded-full border border-foreground/40 transition-colors ${i < typed ? 'bg-foreground' : ''}`} />
                ))}
              </div>
            </div>
            <div className="grid grid-cols-3 gap-1.5">
              {KEYS.map((k, i) => (
                <span key={i} className={`flex h-9 items-center justify-center rounded-lg text-sm font-medium transition-colors ${
                  k === '' ? '' : k === pressing ? 'bg-accent-strong text-accent-strong-foreground' : 'border border-border'}`}>
                  {k === 'del' ? <Delete className="h-4 w-4" /> : k}
                </span>
              ))}
            </div>
          </div>
        ) : (
          <div className={`grid h-full items-center gap-4 p-5 text-center ${portrait ? 'grid-rows-2 content-center' : 'grid-cols-2'}`}>
            <div className="flex flex-col items-center gap-2">
              <span className="flex h-12 w-12 items-center justify-center rounded-full bg-ok-soft text-ok">
                <Check className="h-6 w-6" strokeWidth={3} />
              </span>
              <p className="text-xl font-semibold tracking-tight">{s.name}</p>
              <p className="text-xs text-muted-foreground">등원했어요 · {s.checkInAt}</p>
            </div>
            <div className={`flex flex-col items-center gap-2 border-border ${portrait ? 'border-t pt-4' : 'border-l pl-4'}`}>
              <p className="text-3xl font-bold tabular-nums tracking-tight text-accent-strong">+{s.earnedNow}점</p>
              <p className="text-sm font-medium">내 포인트 <span className="tabular-nums">{s.balance}점</span></p>
              <p className="text-xs text-muted-foreground">{DEMO_RULE.name}까지 {s.remaining}번 남았어요</p>
            </div>
          </div>
        )}
      </div>
    </Device>
  );
}

/** 원장님 태블릿: 오늘 출석 보드 */
export function AcademyTodayDemo({ eager = false }: { eager?: boolean }) {
  const rows = [
    { name: DEMO_STUDENT.name, state: `학원에 있음 ${DEMO_STUDENT.checkInAt}`, mark: '출석' },
    { name: '이서연', state: '학원에 있음 15:08', mark: '지각' },
    { name: '박지호', state: '아직 안 옴', mark: '미등원' },
    { name: '최유나', state: '하원함 16:02', mark: '출석' },
  ];
  return (
    <Device kind="tablet" caption="원장님의 오늘 출석" eager={eager}>
      <Screen title="오늘 출석" sub="12월 15일 (월)">
        <div className="grid grid-cols-4 gap-1.5">
          <Num label="등원" value={12} unit="명" accent />
          <Num label="아직 안 옴" value={3} unit="명" />
          <Num label="미등원" value={1} unit="명" />
          <Num label="지각" value={1} unit="명" />
        </div>
        <div className="flex flex-col gap-1.5 rounded-xl border border-border p-2.5">
          <p className="font-semibold">수학 <span className="font-normal text-muted-foreground">15:00–16:00 · 강사 A</span></p>
          <ul className="grid grid-cols-2 gap-1.5">
            {rows.map((r) => (
              <li key={r.name} className="flex items-center gap-2 rounded-lg bg-foreground/[0.03] px-2 py-1.5">
                <div className="flex min-w-0 flex-col">
                  <span className="font-medium">{r.name}</span>
                  <span className="truncate text-[10px] text-muted-foreground">{r.state}</span>
                </div>
                <span className="ml-auto"><Tag>{r.mark}</Tag></span>
              </li>
            ))}
          </ul>
        </div>
      </Screen>
    </Device>
  );
}

/** 원장님 휴대폰: 학생 포인트 상세 */
export function AcademyPointsDemo({ eager = false }: { eager?: boolean }) {
  const s = DEMO_STUDENT;
  return (
    <Device kind="phone" caption="원장님의 학생 포인트" eager={eager}>
      <Screen title={s.name}>
        <p className="-mt-2 text-2xl font-bold tabular-nums tracking-tight text-accent-strong">{s.balance}점</p>
        <p className="rounded-lg border border-border px-2.5 py-2">
          {DEMO_RULE.name}까지 <span className="font-semibold">{s.remaining}번</span>
          <span className="text-muted-foreground"> (지금 {s.attendance}번)</span>
        </p>
        <div className="flex items-center gap-1.5">
          <span className="flex-1 rounded-lg border border-border px-2 py-2">{DEMO_EXCHANGE_ITEM.name} ({DEMO_EXCHANGE_ITEM.price}점)</span>
          <span className="rounded-lg bg-accent-strong px-3 py-2 font-medium text-accent-strong-foreground">교환</span>
        </div>
        <p className="mt-1 font-semibold">포인트 내역</p>
        <ul className="flex flex-col divide-y divide-border">
          {s.ledger.map((e) => (
            <li key={e.date} className="flex items-center gap-2 py-1.5">
              <span className="w-9 text-[10px] text-muted-foreground">{e.date}</span>
              <span>적립 · {DEMO_RULE.name} (출석 {DEMO_RULE.every}번)</span>
              <span className="ml-auto font-semibold tabular-nums">+{e.amount}</span>
            </li>
          ))}
        </ul>
      </Screen>
    </Device>
  );
}

/** 학원 태블릿: 주간 시간표 */
export function AcademyTimetableDemo({ eager = false }: { eager?: boolean }) {
  const blocks: [number, number, string, string][] = [
    [0, 0, '수학', '강사 A'], [2, 0, '수학', '강사 A'], [4, 0, '수학', '강사 A'],
    [1, 1, '영어', '강사 B'], [3, 1, '영어', '강사 B'],
    [0, 2, '국어', '강사 C'], [2, 2, '국어', '강사 C'],
    [1, 3, '과학', '강사 A'], [3, 3, '과학', '강사 A'],
  ];
  const hours = ['15:00', '16:00', '17:00', '18:00'];
  return (
    <Device kind="tablet" caption="수업·시간표" eager={eager} crop={TIMETABLE_CROP}>
      <Screen title="수업·시간표" sub="12월 25일 휴원">
        <div className="grid grid-cols-[2.5rem_repeat(5,minmax(0,1fr))] gap-1">
          <span />
          {DEMO_WEEK.slice(0, 5).map((d) => <span key={d} className="text-center text-[10px] text-muted-foreground">{d}</span>)}
          {hours.map((h, row) => (
            <div key={h} className="contents">
              <span className="pt-1 text-[10px] text-muted-foreground">{h}</span>
              {[0, 1, 2, 3, 4].map((day) => {
                const b = blocks.find(([d, r]) => d === day && r === row);
                return (
                  <span key={day} className={`flex h-9 flex-col justify-center rounded-md px-1.5 leading-tight ${b ? 'border border-border bg-foreground/[0.03]' : ''}`}>
                    {b && <><span className="font-semibold">{b[2]}</span><span className="text-[9px] text-muted-foreground">{b[3]}</span></>}
                  </span>
                );
              })}
            </div>
          ))}
        </div>
      </Screen>
    </Device>
  );
}

/** 강사 휴대폰: 오늘 일정, 대타, 예상 급여 */
export function AcademyTeacherDemo({ eager = false }: { eager?: boolean }) {
  const t = DEMO_TEACHER;
  return (
    <Device kind="phone" caption="강사의 근무·급여" eager={eager}>
      <Screen title="내 근무">
        <div className="flex flex-col gap-0.5">
          <span className="text-[10px] text-muted-foreground">오늘 일정</span>
          <span className="text-xl font-semibold tabular-nums tracking-tight">{t.today}</span>
          <span className="text-[10px] text-muted-foreground">{t.breakLabel}</span>
        </div>
        <div className="rounded-xl bg-accent-strong py-2.5 text-center text-sm font-semibold text-accent-strong-foreground">출근하기</div>
        <div className="flex flex-col gap-0.5 rounded-xl border border-border px-3 py-2.5">
          <span className="text-[10px] text-muted-foreground">대타 요청</span>
          <span className="font-medium">금 17:00 · 강사 B → 나</span>
        </div>
        <div className="mt-auto flex flex-col gap-0.5 rounded-xl border border-border px-3 py-2.5">
          <span className="text-[10px] text-muted-foreground">12월 예상 급여</span>
          <span className="text-lg font-semibold tabular-nums">{won(t.expectedPay)}</span>
          <span className="text-[10px] text-muted-foreground">{t.hours}시간 × {won(DEMO_HOURLY_WAGE)}</span>
        </div>
      </Screen>
    </Device>
  );
}

/** 원장님 태블릿: 강사별 12월 예상 급여 (강사 A는 강사 화면과 같은 값) */
export function AcademyStaffPayDemo({ eager = false }: { eager?: boolean }) {
  return (
    <Device kind="tablet" caption="원장님의 강사 급여" eager={eager}>
      <Screen title="강사 급여" sub="12월 예상">
        <ul className="flex flex-col divide-y divide-border rounded-xl border border-border px-3">
          {DEMO_STAFF_PAY.map((r) => (
            <li key={r.name} className="flex items-center gap-3 py-2.5">
              <span className="w-14 font-medium">{r.name}</span>
              <span className="tabular-nums text-muted-foreground">{r.hours}시간 × {won(DEMO_HOURLY_WAGE)}</span>
              <span className="ml-auto font-semibold tabular-nums">{won(r.pay)}</span>
            </li>
          ))}
        </ul>
        <div className="flex items-baseline justify-between px-1">
          <span className="text-muted-foreground">합계</span>
          <span className="text-lg font-semibold tabular-nums text-accent-strong">{won(DEMO_STAFF_PAY.reduce((sum, r) => sum + r.pay, 0))}</span>
        </div>
      </Screen>
    </Device>
  );
}

// ---------------- 작은 예시 화면 (첫 화면 /의 흐름·역할 섹션) ----------------

const Panel = ({ caption, title, crop, children }: { caption: string; title: string; crop?: number; children: React.ReactNode }) => (
  <Device kind="panel" caption={caption} crop={crop}>
    <div className="flex flex-col gap-2.5 p-4 text-[11px]">
      <p className="text-xs font-semibold tracking-tight">{title}</p>
      {children}
    </div>
  </Device>
);

/** 흐름 1: 근무·출석이 기록된다 */
export function MiniRecordDemo() {
  return (
    <Panel caption="출퇴근·출석 기록" title="오늘 기록">
      <div className="flex items-center justify-between rounded-lg border border-border px-2.5 py-2">
        <span><span className="font-medium">직원 A</span> <span className="text-muted-foreground">출근</span></span>
        <span className="tabular-nums">08:56</span>
      </div>
      <div className="flex items-center justify-between rounded-lg border border-border px-2.5 py-2">
        <span><span className="font-medium">직원 B</span> <span className="text-muted-foreground">출근</span></span>
        <span className="flex items-center gap-1.5 tabular-nums">09:12 <Tag>지각</Tag></span>
      </div>
      <div className="flex items-center justify-between rounded-lg border border-border px-2.5 py-2">
        <span><span className="font-medium">{DEMO_STUDENT.name}</span> <span className="text-muted-foreground">등원</span></span>
        <span className="tabular-nums">{DEMO_STUDENT.checkInAt}</span>
      </div>
    </Panel>
  );
}

/** 흐름 2: 월 마감 (근무표 × 4주로 계산한 요약) */
export function MiniClosingDemo() {
  return (
    <Panel caption="월 근태 마감" title="12월 근태 마감" crop={CLOSING_CROP}>
      <div className="grid grid-cols-[1fr_auto_auto_auto] gap-x-3 gap-y-1.5 tabular-nums">
        <span className="text-[10px] text-muted-foreground">이름</span>
        <span className="text-[10px] text-muted-foreground">근무일</span>
        <span className="text-[10px] text-muted-foreground">실근무</span>
        <span className="text-[10px] text-muted-foreground">지각</span>
        {DEMO_CLOSING.map((r) => (
          <div key={r.name} className="contents">
            <span className="font-medium">{r.name}</span>
            <span>{r.days}일</span>
            <span>{r.hours}시간</span>
            <span>{r.late}</span>
          </div>
        ))}
      </div>
      <span className="self-start"><Tag tone="working">마감됨 · 기록 잠김</Tag></span>
    </Panel>
  );
}

/** 흐름 3: 보상 계산 (누적 근무 규칙) */
export function MiniRewardDemo() {
  const r = DEMO_REWARD;
  return (
    <Panel caption="보상 대상 계산" title={`누적 ${r.thresholdHours}시간 → ${r.coupon}`}>
      {r.rows.map((row) => (
        <div key={row.name} className="flex items-center justify-between">
          <span><span className="font-medium">{row.name}</span> <span className="tabular-nums text-muted-foreground">{row.monthlyHours}시간</span></span>
          <Tag>{row.eligible ? '대상' : '대상 아님'}</Tag>
        </div>
      ))}
    </Panel>
  );
}

/** 흐름 4: 쿠폰이 직원 쿠폰함에 들어간다 */
export function MiniCouponDemo() {
  return (
    <Panel caption="쿠폰 지급" title="직원 A의 쿠폰함">
      <div className="flex flex-col gap-1 rounded-lg border border-border p-3">
        <span className="text-sm font-semibold">{DEMO_REWARD.coupon}</span>
        <span className="text-[10px] text-muted-foreground">사장님 지급 · 누적 근무 보상</span>
        <span className="font-mono text-sm font-semibold tracking-wider">ABCDE-23456</span>
      </div>
    </Panel>
  );
}

/** 역할 1: 사장님·원장님 관리 화면 */
export function MiniOwnerDemo() {
  return (
    <Panel caption="사장님·원장님 관리 화면" title="오늘">
      <div className="grid grid-cols-3 gap-1.5">
        <Num label="출근" value={3} unit="명" accent />
        <Num label="지각" value={1} unit="명" />
        <Num label="승인 대기" value={1} unit="건" />
      </div>
      <p className="text-muted-foreground">근무표 · 출퇴근 · 급여 · 쿠폰 · 설정</p>
    </Panel>
  );
}

/** 역할 2: 직원·강사 휴대폰 */
export function MiniMemberDemo() {
  return (
    <Panel caption="직원·강사 휴대폰" title="내 근무">
      <div className="flex items-baseline justify-between">
        <span className="text-base font-semibold tabular-nums">{DEMO_MEMBER.today}</span>
        <span className="text-[10px] text-muted-foreground">{DEMO_MEMBER.breakLabel}</span>
      </div>
      <div className="rounded-lg bg-accent-strong py-2 text-center font-semibold text-accent-strong-foreground">출근하기</div>
      <p className="text-muted-foreground">이번 주 {DEMO_MEMBER.weeklyLabel} · 쿠폰 · 명세서</p>
    </Panel>
  );
}

/** 역할 3: 학생 입구 태블릿 */
export function MiniKioskDemo() {
  const st = DEMO_STUDENT;
  return (
    <Panel caption="학생 입구 태블릿" title="출석 번호를 눌러 주세요">
      <div className="flex items-center justify-between rounded-lg border border-border px-3 py-2.5">
        <div className="flex flex-col">
          <span className="text-sm font-semibold">{st.name}</span>
          <span className="text-[10px] text-muted-foreground">등원했어요 · {st.checkInAt}</span>
        </div>
        <div className="flex flex-col items-end">
          <span className="text-lg font-bold tabular-nums text-accent-strong">+{st.earnedNow}점</span>
          <span className="text-[10px] text-muted-foreground">내 포인트 {st.balance}점</span>
        </div>
      </div>
    </Panel>
  );
}
