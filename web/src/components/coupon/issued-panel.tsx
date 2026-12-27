import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router';
import { ChevronLeft, ChevronRight, Ticket } from 'lucide-react';
import { getStudents, type Student } from '@/api/academy';
import {
  cancelCoupon, markCouponUsed, redeemCoupon, searchCoupons, type Coupon, type CouponPage, type CouponRecipient,
  type CouponStatus,
} from '@/api/coupon';
import type { ErrorView } from '@/api/errorMessage';
import { getMembers, type StoreMember } from '@/api/store';
import { CouponIcon } from '@/components/coupon/coupon-icon';
import { CouponStatusBadge, INPUT } from '@/components/coupon/coupon-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { cancelledByLabel, COUPON_STATUS_LABEL, formatCouponCode, recipientName, redeemCodeLabel } from '@/lib/coupon';
import { dateTimeLabel } from '@/lib/closing';
import { dayLabel } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';
import { usePrompt } from '@/lib/usePrompt';
import type { OrgTerms } from '@/lib/orgTerms';
import { useOrgTerms } from '@/lib/useOrgTerms';

/** 서버 CouponCancelRequest.reason @Size(max = 100)와 같게 */
const CANCEL_REASON_MAX_LENGTH = 100;

const PAGE_SIZE = 20;

/** "박직원 님의 아메리카노 1잔, 사용 처리했어요" — 이름을 크게 */
const usedNotice = (c: Coupon) => (
  <p data-testid="used-notice">
    <strong className="text-lg font-bold text-foreground">{recipientName(c)} 님</strong>의 {c.name}, 사용 처리했어요
  </p>
);
const STATUS_FILTERS: (CouponStatus | '')[] = ['', 'AVAILABLE', 'USED', 'EXPIRED', 'CANCELLED'];

/** 받은 사람 필터 값: '' (전체), 'm:{memberId}' (직원·강사), 's:{studentId}' (학원 학생) */
type RecipientFilter = '' | `m:${number}` | `s:${number}`;

/**
 * 지급 내역 (MANAGER 이상): 코드로 사용 처리, 상태·받은 사람 필터, 줄마다 사용 처리·지급 취소.
 * 본인이 받은 쿠폰은 다른 관리자만 사용 처리할 수 있다 (서버가 거절, 버튼은 숨긴다).
 * 학원은 학생이 포인트로 바꾼 쿠폰도 함께 나온다 (취소는 포인트 환불과 함께 포인트 화면에서).
 * recipient="STUDENT": 학원 포인트·쿠폰의 "쿠폰 사용 처리" 탭. 목록은 학생 교환 쿠폰만(서버에서 거름), 받은 사람 필터는 학생만.
 * 코드 입력은 그대로라 강사 쿠폰 코드도 처리된다
 */
export function IssuedPanel({ storeId, myUserId, refreshKey, recipient: only, title = '지급 내역' }: {
  storeId: number;
  myUserId: number | null;
  refreshKey: number;
  recipient?: CouponRecipient;
  title?: string;
}) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [prompt, promptDialog] = usePrompt();
  const [status, setStatus] = useState<CouponStatus | ''>('');
  const [recipient, setRecipient] = useState<RecipientFilter>('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState<CouponPage | null>(null);
  const [members, setMembers] = useState<StoreMember[]>([]);
  const [students, setStudents] = useState<Student[]>([]);
  const [code, setCode] = useState('');
  const [busyId, setBusyId] = useState<number | 'redeem' | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  // 사용 처리 결과는 받은 사람 이름을 크게 보여 준다 (다른 사람 코드를 쓰는지 매장에서 바로 확인)
  const [notice, setNotice] = useState<React.ReactNode>(null);

  const query = useCallback(() => searchCoupons(storeId, {
    status: status || undefined,
    memberId: recipient.startsWith('m:') ? Number(recipient.slice(2)) : undefined,
    studentId: recipient.startsWith('s:') ? Number(recipient.slice(2)) : undefined,
    recipient: only,
    page, size: PAGE_SIZE,
  }), [storeId, status, recipient, only, page]);

  useEffect(() => {
    let ignore = false;
    query()
      .then((r) => !ignore && setResult(r))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, query, refreshKey]);

  useEffect(() => {
    let ignore = false;
    // 퇴사자의 지난 쿠폰도 찾을 수 있게 필터에 함께 둔다. 실패해도 목록·사용 처리는 동작한다
    Promise.all([getMembers(storeId, 'ACTIVE'), getMembers(storeId, 'LEFT')])
      .then(([active, left]) => !ignore && setMembers([...active, ...left]))
      .catch(() => undefined);
    // 학원: 학생 교환 쿠폰도 찾을 수 있게 수강 중·퇴원 학생을 필터에 둔다
    if (terms.type === 'ACADEMY') {
      Promise.all([getStudents(storeId, { status: 'ACTIVE' }), getStudents(storeId, { status: 'LEFT' })])
        .then(([active, left]) => !ignore && setStudents([...active, ...left]))
        .catch(() => undefined);
    }
    return () => {
      ignore = true;
    };
  }, [storeId, terms.type]);

  const run = async (key: number | 'redeem', action: () => Promise<Coupon>, done: (c: Coupon) => React.ReactNode) => {
    setError(null);
    setNotice(null);
    setBusyId(key);
    try {
      const coupon = await action();
      setNotice(done(coupon));
      setResult(await query());
      return true;
    } catch (e) {
      setError(handleError(e));
      return false;
    } finally {
      setBusyId(null);
    }
  };

  const redeem = async () => {
    const ok = await run('redeem', () => redeemCoupon(storeId, code), usedNotice);
    if (ok) setCode('');
  };

  const use = async (c: Coupon) => {
    if (!(await confirm({ title: `${recipientName(c)}님의 "${c.name}" 쿠폰을 사용 처리할까요?`, confirmLabel: '사용 처리' }))) return;
    void run(c.couponId, () => markCouponUsed(storeId, c.couponId), usedNotice);
  };

  // 되돌릴 수 없으니 빨간 확인 버튼. 사유는 선택: 비우고 확인해도 취소, 닫기면 그대로 둔다
  const cancel = async (c: Coupon) => {
    const reason = await prompt({
      title: `${recipientName(c)}님의 "${c.name}" 쿠폰 지급을 취소할까요?`,
      description: '되돌릴 수 없어요.',
      label: '취소 사유 (선택)',
      maxLength: CANCEL_REASON_MAX_LENGTH,
      confirmLabel: '지급 취소',
      danger: true,
    });
    if (reason === null) return;
    void run(c.couponId, () => cancelCoupon(storeId, c.couponId, reason), () => '지급을 취소했어요.');
  };

  const filter = (setter: () => void) => {
    setter();
    setPage(0);
  };

  return (
    <Section title={title}>
    {confirmDialog}
    {promptDialog}
      <div className="flex flex-col gap-5">
        <form className="flex flex-wrap items-end gap-2 rounded-2xl bg-violet-500/5 p-4"
          onSubmit={(e) => { e.preventDefault(); void redeem(); }}>
          <label className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
            {redeemCodeLabel(terms)}
            <input required value={code} onChange={(e) => setCode(e.target.value)} maxLength={20}
              placeholder="ABCDE-23456" autoComplete="off"
              className={`${INPUT} w-48 font-mono uppercase tracking-wider text-foreground`} />
          </label>
          <button type="submit" disabled={busyId !== null || code.trim() === ''} className={`${buttonStyles.primarySmall} flex items-center gap-1.5`}>
            <Ticket className="h-4 w-4" /> {busyId === 'redeem' ? '처리 중...' : '사용 처리'}
          </button>
        </form>

        {notice && <div role="status" className="rounded-2xl bg-violet-500/10 px-4 py-3 text-sm text-violet-700 dark:text-violet-300">{notice}</div>}
        <FormError message={error?.message} details={error?.details} />

        <div className="flex flex-wrap items-center gap-2">
          <div role="group" aria-label="상태" className="flex flex-wrap gap-1 rounded-2xl bg-foreground/5 p-1">
            {STATUS_FILTERS.map((s) => (
              <button key={s || 'all'} type="button" aria-pressed={status === s} onClick={() => filter(() => setStatus(s))}
                className={`rounded-xl px-3 py-1 text-sm font-medium ${status === s ? 'bg-background shadow-sm' : 'text-muted-foreground hover:text-foreground'}`}>
                {s ? COUPON_STATUS_LABEL[s] : '전체'}
              </button>
            ))}
          </div>
          <RecipientSelect terms={terms} members={only === 'STUDENT' ? [] : members} students={students} value={recipient}
            studentsOnly={only === 'STUDENT'}
            onChange={(v) => filter(() => setRecipient(v))} />
        </div>

        {result === null && !error && <LoadingBlock lines={2} />}
        {result?.items.length === 0 && (
          <p className="text-sm text-muted-foreground">{only === 'STUDENT' ? '학생이 교환한 쿠폰이 없어요.' : '지급 내역이 없어요.'}</p>
        )}
        {result && result.items.length > 0 && (
          <ul className="flex flex-col divide-y divide-border">
            {result.items.map((c) => (
              <li key={c.couponId} data-testid="issued-coupon" className="flex flex-wrap items-center justify-between gap-3 py-3">
                <div className="flex min-w-0 flex-col gap-1">
                  <div className="flex flex-wrap items-center gap-1.5">
                    <span className="font-medium">{recipientName(c)}</span>
                    <span className="flex items-center gap-1.5"><CouponIcon iconKey={c.iconKey} size="sm" /> {c.name}</span>
                    <CouponStatusBadge status={c.status} />
                  </div>
                  <p className="text-xs text-muted-foreground">
                    {dayLabel(c.issuedAt.slice(0, 10))} 지급 · {c.issuedByName}{c.reason && ` · ${c.reason}`}
                    {' · '}{dayLabel(c.lastValidDate)}까지
                    <span className="ml-1 font-mono">{formatCouponCode(c.code)}</span>
                  </p>
                  {c.status === 'USED' && c.usedAt && (
                    <p className="text-xs text-muted-foreground">사용 {dateTimeLabel(c.usedAt)} · {c.usedByName}</p>
                  )}
                  {c.status === 'CANCELLED' && c.cancelledAt && (
                    <p className="text-xs text-destructive">
                      취소 {dateTimeLabel(c.cancelledAt)} · {cancelledByLabel(c)}{c.cancelReason && ` · ${c.cancelReason}`}
                    </p>
                  )}
                </div>
                {c.status === 'AVAILABLE' && (
                  <div className="flex gap-2">
                    {/* 본인이 받은 쿠폰은 다른 관리자가 사용 처리한다 */}
                    {members.find((m) => m.memberId === c.memberId)?.userId !== myUserId && (
                      <button type="button" disabled={busyId !== null} className={buttonStyles.primarySmall} onClick={() => use(c)}>
                        사용 처리
                      </button>
                    )}
                    {c.studentId === null ? (
                      <button type="button" disabled={busyId !== null} className={buttonStyles.danger} onClick={() => cancel(c)}>
                        지급 취소
                      </button>
                    ) : (
                      // 학생 교환 쿠폰은 포인트를 돌려줘야 해서 포인트 화면에서 교환 취소한다.
                      // 포인트·쿠폰 안의 탭이면 같은 화면의 학생 포인트 탭으로 (강사 쿠폰 화면은 그대로)
                      only === 'STUDENT' ? (
                        <Link to={`/stores/${storeId}/points?tab=students`} className="self-center text-xs text-violet-600 hover:underline">
                          교환 취소는 학생 포인트 탭에서
                        </Link>
                      ) : (
                        // 포인트·쿠폰 첫 탭은 쿠폰 사용 처리라 학생 포인트 탭을 바로 연다
                        <Link to={`/stores/${storeId}/points?tab=students`} className="self-center text-xs text-violet-600 hover:underline">
                          교환 취소는 포인트 화면에서
                        </Link>
                      )
                    )}
                  </div>
                )}
              </li>
            ))}
          </ul>
        )}
        {result && result.totalPages > 1 && (
          <div className="flex items-center justify-center gap-2">
            <button type="button" aria-label="이전 페이지" disabled={page === 0} className={buttonStyles.secondary} onClick={() => setPage(page - 1)}>
              <ChevronLeft className="h-4 w-4" />
            </button>
            <span className="text-sm tabular-nums">{page + 1} / {result.totalPages}</span>
            <button type="button" aria-label="다음 페이지" disabled={page + 1 >= result.totalPages} className={buttonStyles.secondary} onClick={() => setPage(page + 1)}>
              <ChevronRight className="h-4 w-4" />
            </button>
          </div>
        )}
      </div>
    </Section>
  );
}

/** 받은 사람 필터. 학원이면 강사·학생을 묶어 보여 준다 */
export function RecipientSelect({ terms, members, students, value, onChange, studentsOnly = false }: {
  terms: OrgTerms;
  members: StoreMember[];
  students: Student[];
  value: RecipientFilter;
  onChange: (value: RecipientFilter) => void;
  /** 학생만 고르기 (학원 포인트·쿠폰의 쿠폰 사용 처리) */
  studentsOnly?: boolean;
}) {
  const memberOptions = members.map((m) => (
    <option key={`m${m.memberId}`} value={`m:${m.memberId}`}>{m.name}{m.status === 'LEFT' ? ' (퇴사)' : ''}</option>
  ));
  const academy = terms.type === 'ACADEMY';
  if (studentsOnly) {
    return (
      <select aria-label="학생" value={value} onChange={(e) => onChange(e.target.value as RecipientFilter)} className={`${INPUT} py-2`}>
        <option value="">모든 학생</option>
        {students.map((s) => (
          <option key={`s${s.studentId}`} value={`s:${s.studentId}`}>{s.name}{s.status === 'LEFT' ? ' (퇴원)' : ''}</option>
        ))}
      </select>
    );
  }
  return (
    <select aria-label={academy ? '받은 사람' : terms.member} value={value}
      onChange={(e) => onChange(e.target.value as RecipientFilter)} className={`${INPUT} py-2`}>
      <option value="">{academy ? `모든 ${terms.member}·학생` : `모든 ${terms.member}`}</option>
      {academy ? (
        <>
          <optgroup label={terms.member}>{memberOptions}</optgroup>
          <optgroup label="학생">
            {students.map((s) => (
              <option key={`s${s.studentId}`} value={`s:${s.studentId}`}>{s.name}{s.status === 'LEFT' ? ' (퇴원)' : ''}</option>
            ))}
          </optgroup>
        </>
      ) : memberOptions}
    </select>
  );
}
