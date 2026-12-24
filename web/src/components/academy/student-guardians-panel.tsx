import { useCallback, useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { Copy, Printer } from 'lucide-react';
import {
  getStudentGuardians, issueLinkCode, MAX_GUARDIANS, removeGuardian, revokeLinkCode, type LinkCodeIssued, type StudentGuardians,
} from '@/api/guardian';
import type { ErrorView } from '@/api/errorMessage';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { formatLinkCode, linkGuideUrl, monthDay, monthDayTime } from '@/lib/guardian';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';

/**
 * 학생 상세 "보호자" (원장·실장, 설계 6.1·7.3): 연결 코드 발급(1회 표시·복사·인쇄 안내문·폐기),
 * 연결된 보호자 목록(이름·이메일·연결 시각)과 해제. 코드 원문은 화면 상태에만 있어 이 화면을 벗어나면 사라진다
 */
export function StudentGuardiansPanel({ storeId, studentId, studentName, academyName, active }: {
  storeId: number;
  studentId: number;
  studentName: string;
  academyName: string;
  /** 수강 중일 때만 코드를 발급할 수 있다 */
  active: boolean;
}) {
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [data, setData] = useState<StudentGuardians | null>(null);
  const [issued, setIssued] = useState<LinkCodeIssued | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);

  const load = useCallback(() => getStudentGuardians(storeId, studentId).then(setData), [storeId, studentId]);

  useEffect(() => {
    let ignore = false;
    getStudentGuardians(storeId, studentId)
      .then((result) => !ignore && setData(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, studentId]);

  const run = async (action: () => Promise<void>) => {
    setBusy(true);
    setError(null);
    try {
      await action();
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  const issue = async () => {
    if ((data?.activeCode || issued) && !(await confirm({
      title: '연결 코드를 새로 발급할까요?',
      description: '아직 쓰지 않은 이전 코드는 바로 못 쓰게 돼요.',
      confirmLabel: '새로 발급',
    }))) return;
    void run(async () => {
      setIssued(await issueLinkCode(storeId, studentId));
      await load();
    });
  };

  const revoke = async () => {
    if (!(await confirm({
      title: '연결 코드를 폐기할까요?', description: '이 코드로는 더 연결할 수 없어요.', confirmLabel: '폐기', danger: true,
    }))) return;
    void run(async () => {
      await revokeLinkCode(storeId, studentId);
      setIssued(null);
      await load();
    });
  };

  const remove = async (linkId: number, name: string) => {
    if (!(await confirm({
      title: `${name} 님의 연결을 해제할까요?`,
      description: '이 보호자는 더 이상 자녀 정보를 볼 수 없어요. 다시 연결하려면 새 코드가 필요해요.',
      confirmLabel: '해제', danger: true,
    }))) return;
    void run(async () => {
      await removeGuardian(storeId, studentId, linkId);
      await load();
    });
  };

  const full = (data?.guardians.length ?? 0) >= MAX_GUARDIANS;
  const pending = data?.activeCode ?? null;

  return (
    <section className="flex flex-col gap-3" data-testid="student-guardians">
      {confirmDialog}
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h3 className="text-sm font-semibold">
          보호자 <span className="font-normal text-muted-foreground">{data ? `${data.guardians.length}/${MAX_GUARDIANS}명` : ''}</span>
        </h3>
        {active && (
          <button type="button" disabled={busy || data === null || full} className={buttonStyles.secondary}
            onClick={() => void issue()}>
            연결 코드 발급
          </button>
        )}
      </div>
      <FormError message={error?.message} details={error?.details} />
      {active && full && (
        <p className="text-xs text-muted-foreground" data-testid="guardian-full">
          보호자는 {MAX_GUARDIANS}명까지 연결할 수 있어요. 새로 연결하려면 기존 연결을 해제해 주세요.
        </p>
      )}

      {issued && (
        <LinkCodeReveal issued={issued} studentName={studentName} academyName={academyName}
          busy={busy} onRevoke={() => void revoke()} />
      )}
      {!issued && pending && (
        <p className="flex flex-wrap items-center gap-2 rounded-2xl bg-foreground/5 px-3 py-2 text-sm" data-testid="pending-code">
          {pending.expired ? '발급한 코드가 만료됐어요' : `발급한 코드가 있어요 · ${monthDay(pending.expiresAt)} 만료`}
          <span className="text-xs text-muted-foreground">(코드는 발급할 때만 볼 수 있어요)</span>
          <button type="button" disabled={busy} className={`${buttonStyles.secondary} ml-auto`} onClick={() => void revoke()}>폐기</button>
        </p>
      )}

      {data && data.guardians.length === 0 && (
        <p className="text-sm text-muted-foreground">연결된 보호자가 없어요.</p>
      )}
      <ul className="flex flex-col gap-1.5 text-sm">
        {data?.guardians.map((g) => (
          <li key={g.linkId} data-testid="guardian-row"
            className="flex flex-wrap items-center gap-x-3 gap-y-1 rounded-2xl bg-foreground/5 px-3 py-2">
            <span className="font-medium">{g.name}</span>
            <span className="break-all text-muted-foreground">{g.email}</span>
            <span className="text-xs text-muted-foreground">{monthDayTime(g.linkedAt)} 연결</span>
            <button type="button" disabled={busy} className={`${buttonStyles.secondary} ml-auto`}
              onClick={() => void remove(g.linkId, g.name)}>
              해제
            </button>
          </li>
        ))}
      </ul>
    </section>
  );
}

/**
 * 방금 발급한 코드 (1회 표시). 화면 읽기 프로그램이 바로 읽고(aria-live), 복사가 안 되는 환경(HTTPS 아님 등)에서는
 * 코드 글자를 골라 둬서 직접 복사할 수 있게 한다. 인쇄하면 연결 안내문만 종이에 나온다
 */
function LinkCodeReveal({ issued, studentName, academyName, busy, onRevoke }: {
  issued: LinkCodeIssued;
  studentName: string;
  academyName: string;
  busy: boolean;
  onRevoke: () => void;
}) {
  const codeRef = useRef<HTMLElement>(null);
  const [copy, setCopy] = useState<'done' | 'failed' | null>(null);
  const shown = formatLinkCode(issued.code);

  const selectCode = () => {
    const el = codeRef.current;
    const selection = window.getSelection();
    if (!el || !selection) return;
    const range = document.createRange();
    range.selectNodeContents(el);
    selection.removeAllRanges();
    selection.addRange(range);
  };

  const copyCode = async () => {
    try {
      if (!navigator.clipboard) throw new Error('clipboard unavailable');
      await navigator.clipboard.writeText(issued.code);
      setCopy('done');
    } catch {
      setCopy('failed');
      selectCode();
    }
  };

  return (
    <div className="flex flex-col gap-3 rounded-3xl border-2 border-violet-400/60 bg-violet-500/5 p-4" data-testid="link-code-reveal">
      <div role="status" aria-live="polite" className="flex flex-col gap-1">
        <p className="text-sm text-muted-foreground">{studentName} 학생의 보호자 연결 코드</p>
        <code ref={codeRef} data-testid="link-code"
          className="select-all font-mono text-3xl font-semibold tracking-[0.15em] tabular-nums">{shown}</code>
        <p className="text-sm">{monthDayTime(issued.expiresAt)}까지 · 한 번만 쓸 수 있어요</p>
      </div>
      <ul className="flex list-disc flex-col gap-0.5 pl-5 text-xs text-muted-foreground">
        <li>이 화면을 벗어나면 코드를 다시 볼 수 없어요. 잃어버리면 새로 발급하세요.</li>
        <li>코드는 보호자에게 직접 전달하세요 (단체 채팅방·게시판에 올리지 마세요).</li>
      </ul>
      <div className="flex flex-wrap gap-2">
        <button type="button" className={`${buttonStyles.secondary} flex items-center gap-2 bg-background`} onClick={() => void copyCode()}>
          <Copy className="h-4 w-4" aria-hidden="true" /> 코드 복사
        </button>
        <button type="button" className={`${buttonStyles.secondary} flex items-center gap-2 bg-background`} onClick={() => window.print()}>
          <Printer className="h-4 w-4" aria-hidden="true" /> 연결 안내문 인쇄
        </button>
        <button type="button" disabled={busy} className={buttonStyles.danger} onClick={onRevoke}>폐기</button>
      </div>
      <p role="status" aria-live="polite" className="text-xs" data-testid="copy-status">
        {copy === 'done' && '복사했어요.'}
        {copy === 'failed' && '복사하지 못했어요. 코드를 골라 두었으니 직접 복사해 주세요.'}
      </p>
      <LinkGuidePrint code={shown} expiresAt={issued.expiresAt} studentName={studentName} academyName={academyName} />
    </div>
  );
}

/**
 * 인쇄용 연결 안내문 (보호자에게 전달). 화면에는 보이지 않고, 보여 주는 동안 앱 본문(#root)을 인쇄에서 빼
 * 이 안내문만 종이에 나오게 한다 (동의서·PIN 카드와 같은 window.print 방식)
 */
function LinkGuidePrint({ code, expiresAt, studentName, academyName }: {
  code: string;
  expiresAt: string;
  studentName: string;
  academyName: string;
}) {
  useEffect(() => {
    const root = document.getElementById('root');
    root?.classList.add('print:hidden');
    return () => root?.classList.remove('print:hidden');
  }, []);

  return createPortal(
    <article data-testid="link-guide" className="hidden flex-col gap-4 p-8 text-sm leading-relaxed text-black print:flex">
      <h2 className="text-xl font-semibold">{academyName} 보호자 앱 연결 안내</h2>
      <p>{studentName} 학생의 출석과 출석 보상을 보호자 앱에서 볼 수 있어요.</p>
      <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-2">
        <dt className="font-medium">연결 코드</dt>
        <dd className="font-mono text-2xl font-semibold tracking-[0.15em]">{code}</dd>
        <dt className="font-medium">사용 기한</dt>
        <dd>{monthDayTime(expiresAt)}까지 (한 번만 쓸 수 있어요)</dd>
      </dl>
      <ol className="flex list-decimal flex-col gap-1 pl-5">
        <li>휴대폰이나 컴퓨터에서 <strong>{linkGuideUrl(window.location.origin)}</strong> 에 들어가세요.</li>
        <li>처음이면 회원가입 후 이메일 인증을 마치세요.</li>
        <li>"자녀 연결"에서 위 코드를 입력하세요.</li>
      </ol>
      <p className="text-xs">코드는 보호자 본인만 사용해 주세요. 기한이 지나거나 잃어버리면 학원에 새 코드를 요청하세요.</p>
    </article>,
    document.body,
  );
}
