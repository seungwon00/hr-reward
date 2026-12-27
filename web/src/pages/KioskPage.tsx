import { useCallback, useEffect, useState } from 'react';
import { Delete, Lock, PlugZap, WifiOff } from 'lucide-react';
import { ApiError } from '@/api/client';
import {
  kioskCancel, kioskConfirm, kioskLookup, kioskMe, kioskPair, type KioskLookup, type KioskMe, type VisitResult,
} from '@/api/kiosk';
import { CouponIcon } from '@/components/coupon/coupon-icon';
import { CheckInSuccess } from '@/components/illustrations/check-in-success';
import { CheckOutWave } from '@/components/illustrations/check-out-wave';
import {
  actionLabel, canSubmitPin, clockOf, kioskErrorView, pressDigit, RESULT_SECONDS, resultGreeting, type KioskView,
} from '@/lib/studentAttendance';
import { nextGoalText } from '@/lib/studentPoints';

/**
 * 학원 입구 태블릿 화면 (/kiosk). 로그인 없이 원장이 발급한 연결 코드로 한 번 연결하면, 그 뒤로는 HttpOnly 쿠키로 동작한다.
 * 학생: PIN → "김민준 등원할까요?" → 맞아요 → 결과(5초 뒤 키패드). 세로·가로 모두 키패드가 한 화면에 들어오게 그린다
 */
export default function KioskPage() {
  const [view, setView] = useState<KioskView>({ kind: 'loading' });
  const [me, setMe] = useState<KioskMe | null>(null);
  const [pin, setPin] = useState('');
  const [busy, setBusy] = useState(false);

  const load = useCallback(() => {
    kioskMe()
      .then((result) => {
        setMe(result);
        setView({ kind: 'keypad' });
      })
      .catch((e: unknown) => {
        // 쿠키가 없으면(처음) 연결 화면, 있었는데 끊겼으면(D002) 끊김 안내
        if (e instanceof ApiError && e.status === 401 && e.code !== 'D002') setView({ kind: 'pairing' });
        else setView(kioskErrorView(e));
      });
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const fail = (e: unknown) => {
    setPin('');
    setView(kioskErrorView(e));
  };

  const submitPin = useCallback((value: string) => {
    if (!canSubmitPin(value) || busy) return;
    setBusy(true);
    kioskLookup(value)
      .then((lookup) => setView({ kind: 'confirm', lookup }))
      .catch(fail)
      .finally(() => {
        setPin('');
        setBusy(false);
      });
  }, [busy]);

  const answer = (lookup: KioskLookup, yes: boolean) => {
    if (busy) return;
    setBusy(true);
    (yes ? kioskConfirm(lookup.confirmId).then((result) => setView({ kind: 'result', result }))
      : kioskCancel(lookup.confirmId).then(() => setView({ kind: 'keypad' })))
      .catch(fail)
      .finally(() => setBusy(false));
  };

  // 이름 확인은 확인 번호 유효 시간 안에만, 결과는 5초만 보여 주고 키패드로 돌아간다
  useEffect(() => {
    if (view.kind !== 'confirm' && view.kind !== 'result') return;
    const seconds = view.kind === 'confirm' ? view.lookup.expiresInSeconds : RESULT_SECONDS;
    const timer = setTimeout(() => setView({ kind: 'keypad' }), seconds * 1000);
    return () => clearTimeout(timer);
  }, [view]);

  // 실물 키보드(테스트·외장 키패드)로도 입력할 수 있게
  useEffect(() => {
    if (view.kind !== 'keypad') return;
    const onKey = (event: KeyboardEvent) => {
      if (/^[0-9]$/.test(event.key)) setPin((p) => pressDigit(p, event.key));
      else if (event.key === 'Backspace') setPin((p) => p.slice(0, -1));
      else if (event.key === 'Enter') submitPin(pin);
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [view.kind, pin, submitPin]);

  return (
    <main className="flex min-h-dvh flex-col bg-background text-foreground select-none">
      <header className="flex items-center justify-between px-6 py-4 text-sm text-muted-foreground">
        <span className="font-semibold text-foreground">{me?.academyName ?? '출석 태블릿'}</span>
        {me && <span>{me.deviceName}</span>}
      </header>
      <div className="flex flex-1 items-center justify-center p-4 sm:p-6">
        {view.kind === 'loading' && <p className="text-xl text-muted-foreground">불러오는 중...</p>}
        {view.kind === 'pairing' && (
          <KioskPairing message={view.message} busy={busy} onPair={(code) => {
            setBusy(true);
            kioskPair(code)
              .then((result) => {
                setMe(result);
                setView({ kind: 'keypad' });
              })
              .catch((e: unknown) => setView(e instanceof ApiError && e.status !== 0
                ? { kind: 'pairing', message: e.message } : kioskErrorView(e)))
              .finally(() => setBusy(false));
          }} />
        )}
        {view.kind === 'keypad' && (
          <KioskKeypad pin={pin} message={view.message} tone={view.tone} busy={busy}
            onDigit={(d) => setPin((p) => pressDigit(p, d))}
            onBackspace={() => setPin((p) => p.slice(0, -1))}
            onSubmit={() => submitPin(pin)} />
        )}
        {view.kind === 'confirm' && (
          <KioskConfirm lookup={view.lookup} busy={busy} onAnswer={(yes) => answer(view.lookup, yes)} />
        )}
        {view.kind === 'result' && <KioskResult result={view.result} />}
        {view.kind === 'locked' && (
          <KioskNotice icon={<Lock className="h-10 w-10" />} title="태블릿이 잠겼어요"
            body="잘못 누른 번호가 너무 많아요. 원장님께 말해 주세요." action="다시 확인" onAction={load} />
        )}
        {view.kind === 'disconnected' && (
          <KioskNotice icon={<PlugZap className="h-10 w-10" />} title="연결이 끊겼어요"
            body="원장님이 이 태블릿 사용을 멈췄거나 다시 연결해야 해요." action="연결 코드 입력"
            onAction={() => setView({ kind: 'pairing' })} />
        )}
        {view.kind === 'offline' && (
          <KioskNotice icon={<WifiOff className="h-10 w-10" />} title="인터넷에 연결할 수 없어요"
            body="와이파이를 확인한 뒤 다시 시도해 주세요." action="다시 시도" onAction={load} />
        )}
      </div>
    </main>
  );
}

const KEYS = ['1', '2', '3', '4', '5', '6', '7', '8', '9'];
const BIG_BUTTON = 'flex items-center justify-center rounded-3xl border border-border bg-card text-4xl font-semibold tabular-nums shadow-sm active:scale-95 active:bg-foreground/5 transition disabled:opacity-40';

export function KioskKeypad({ pin, message, tone = 'error', busy, onDigit, onBackspace, onSubmit }: {
  pin: string;
  message?: string;
  /** error: 번호 틀림 등(빨강) / info: "방금 등원했어요" 같은 안내 */
  tone?: 'error' | 'info';
  busy: boolean;
  onDigit: (digit: string) => void;
  onBackspace: () => void;
  onSubmit: () => void;
}) {
  return (
    // 세로: 위에 안내·입력 칸, 아래 키패드 / 가로: 왼쪽 안내, 오른쪽 키패드
    <div className="flex w-full max-w-md flex-col gap-6 landscape:max-w-4xl landscape:flex-row landscape:items-center landscape:gap-12">
      <div className="flex flex-col items-center gap-4 landscape:flex-1">
        <h1 className="text-3xl font-bold">출석 번호를 눌러 주세요</h1>
        <output aria-label="입력한 번호" className="flex h-16 items-center gap-3" data-testid="pin-dots">
          {Array.from({ length: Math.max(4, pin.length) }, (_, i) => (
            <span key={i} className={`h-5 w-5 rounded-full ${i < pin.length ? 'bg-violet-600' : 'bg-foreground/15'}`} />
          ))}
        </output>
        {tone === 'info'
          ? <p role="status" className="min-h-7 text-center text-lg font-medium text-violet-600">{message ?? ''}</p>
          : <p role="alert" className="min-h-7 text-center text-lg font-medium text-destructive">{message ?? ''}</p>}
      </div>
      <div className="grid grid-cols-3 gap-3 landscape:w-[26rem] landscape:shrink-0">
        {KEYS.map((key) => (
          <button key={key} type="button" className={`${BIG_BUTTON} h-20 sm:h-24 landscape:h-20`}
            onClick={() => onDigit(key)}>{key}</button>
        ))}
        <button type="button" aria-label="지우기" className={`${BIG_BUTTON} h-20 sm:h-24 landscape:h-20`} onClick={onBackspace}>
          <Delete className="h-8 w-8" />
        </button>
        <button type="button" className={`${BIG_BUTTON} h-20 sm:h-24 landscape:h-20`} onClick={() => onDigit('0')}>0</button>
        <button type="button" disabled={busy || !canSubmitPin(pin)} onClick={onSubmit}
          className={`${BIG_BUTTON} h-20 border-violet-600 bg-violet-600 text-2xl text-white sm:h-24 landscape:h-20`}>
          확인
        </button>
      </div>
    </div>
  );
}

export function KioskConfirm({ lookup, busy, onAnswer }: {
  lookup: KioskLookup;
  busy: boolean;
  onAnswer: (yes: boolean) => void;
}) {
  return (
    <div className="flex w-full max-w-2xl flex-col items-center gap-10 text-center">
      <p className="text-4xl font-bold leading-snug sm:text-5xl">
        <span className="text-violet-600">{lookup.studentName}</span>
        <br className="landscape:hidden" /> {actionLabel(lookup.action)}할까요?
      </p>
      <div className="grid w-full grid-cols-2 gap-4">
        <button type="button" disabled={busy} onClick={() => onAnswer(true)}
          className={`${BIG_BUTTON} h-28 border-violet-600 bg-violet-600 text-white`}>맞아요</button>
        <button type="button" disabled={busy} onClick={() => onAnswer(false)} className={`${BIG_BUTTON} h-28`}>
          아니에요
        </button>
      </div>
      <p className="text-base text-muted-foreground">내 이름이 아니면 &lsquo;아니에요&rsquo;를 눌러 주세요.</p>
    </div>
  );
}

export function KioskResult({ result }: { result: VisitResult }) {
  const points = result.points;
  const earned = points !== null && points.earned > 0;
  const checkIn = result.action === 'CHECK_IN';
  // 다음 목표: 교환 상품 기준 ("간식 1개까지 10점 남았어요 (출석 약 1번)"), 상품이 없으면 규칙 기준
  const nextGoal = points ? nextGoalText(points.nextItem, points.nextReward) : null;
  // 등원은 큰 체크, 하원은 손 흔들기 (설계 4.2). 아이가 결과를 바로 알아보게 하는 의미 있는 그림이라 role="img" + 이름.
  // 위쪽 1/3 이내 크기, 등장은 300ms 이하이고 동작 줄이기 설정이면 움직이지 않는다
  const Art = checkIn ? CheckInSuccess : CheckOutWave;
  return (
    <div className="relative flex flex-col items-center gap-4 text-center" data-testid="kiosk-result">
      {earned && <Celebration />}
      <Art label={checkIn ? '등원 완료' : '하원 완료'}
        className="h-28 w-auto text-foreground/70 motion-safe:animate-in motion-safe:zoom-in-90 motion-safe:duration-300 sm:h-36" />
      <p className="text-3xl font-semibold text-violet-600">{resultGreeting(result)}</p>
      <p className="text-5xl font-bold sm:text-6xl">{result.studentName}</p>
      <p className="text-2xl tabular-nums text-muted-foreground">
        {actionLabel(result.action)} {clockOf(result.at)}
      </p>
      {points && (
        <div className="mt-2 flex flex-col items-center gap-2" data-testid="kiosk-points">
          {earned && (
            <p className="text-6xl font-extrabold text-amber-500 tabular-nums motion-safe:animate-in motion-safe:zoom-in-50 motion-safe:duration-300 sm:text-7xl">
              +{points.earned}점!
            </p>
          )}
          <p className="text-2xl font-semibold tabular-nums">내 포인트 {points.balance.toLocaleString()}점</p>
          {nextGoal && (
            <p className="flex flex-wrap items-center justify-center gap-x-2 text-2xl text-muted-foreground" data-testid="kiosk-next-goal">
              {/* 교환 상품 아이콘 (상품이 없으면 포인트 규칙 아이콘). 글자가 뜻을 전해서 그림은 장식 */}
              {points.nextItem
                ? <CouponIcon iconKey={points.nextItem.iconKey} size="lg" />
                : <CouponIcon iconKey={points.nextReward?.iconKey} kind="rule" size="lg" />}
              <span className={points.nextItem?.pointsLeft === 0 ? 'font-bold text-violet-600' : ''}>{nextGoal}</span>
            </p>
          )}
        </div>
      )}
    </div>
  );
}

// 포인트를 받았을 때만 잠깐 터지는 축하 효과: 한 번만 300ms 튀어 오른다 (설계 8장). 움직임 줄이기 설정이면 생략
function Celebration() {
  const sparks = ['🎉', '⭐', '✨', '🎊', '⭐', '🎉'];
  return (
    <div aria-hidden className="pointer-events-none absolute inset-x-0 -top-10 flex justify-center gap-6 text-4xl motion-reduce:hidden">
      {sparks.map((s, i) => (
        <span key={i} className="motion-safe:animate-bounce" style={CELEBRATION_MOTION}>{s}</span>
      ))}
    </div>
  );
}

/** 축하 효과 움직임: 300ms 한 번 (자동으로 닫히는 시간 RESULT_SECONDS와는 무관) */
const CELEBRATION_MOTION = { animationDuration: '300ms', animationIterationCount: 1 } as const;

export function KioskPairing({ message, busy, onPair }: {
  message?: string;
  busy: boolean;
  onPair: (code: string) => void;
}) {
  const [code, setCode] = useState('');
  return (
    <form className="flex w-full max-w-md flex-col gap-5" onSubmit={(e) => {
      e.preventDefault();
      if (code.trim()) onPair(code.trim());
    }}>
      <h1 className="text-3xl font-bold">태블릿 연결</h1>
      <p className="text-muted-foreground">
        원장님 화면의 학원 관리 → 출석 태블릿에서 &lsquo;태블릿 추가&rsquo;를 누르면 나오는 8자리 연결 코드를 입력하세요. 코드는 10분 동안 한 번만 쓸 수 있어요.
      </p>
      <label htmlFor="kiosk-pairing-code" className="text-sm font-medium text-muted-foreground">연결 코드</label>
      <input id="kiosk-pairing-code" value={code} onChange={(e) => setCode(e.target.value.toUpperCase())}
        autoComplete="off" autoCapitalize="characters" spellCheck={false} maxLength={12}
        className="rounded-2xl border border-border bg-card p-4 text-center font-mono text-3xl tracking-[0.3em]" />
      <p role="alert" className="min-h-6 text-sm text-destructive">{message ?? ''}</p>
      <button type="submit" disabled={busy || code.trim() === ''}
        className="rounded-2xl bg-violet-600 p-4 text-xl font-semibold text-white disabled:opacity-40">
        {busy ? '연결 중...' : '연결'}
      </button>
    </form>
  );
}

export function KioskNotice({ icon, title, body, action, onAction }: {
  icon: React.ReactNode;
  title: string;
  body: string;
  action: string;
  onAction: () => void;
}) {
  return (
    <div className="flex max-w-lg flex-col items-center gap-5 text-center">
      <span className="flex h-20 w-20 items-center justify-center rounded-3xl bg-foreground/5 text-muted-foreground">{icon}</span>
      <h1 className="text-3xl font-bold">{title}</h1>
      <p className="text-lg text-muted-foreground">{body}</p>
      <button type="button" onClick={onAction} className="rounded-2xl border border-border px-6 py-3 text-lg font-medium">
        {action}
      </button>
    </div>
  );
}
