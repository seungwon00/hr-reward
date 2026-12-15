import { useEffect, useState } from 'react';
import {
  approveCorrection, getPendingCorrections, rejectCorrection, type CorrectionRequest,
} from '@/api/attendance';
import { useCorrectionErrorHandler } from '@/components/attendance/use-correction-error';
import { Panel } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { dateTimeLabel } from '@/lib/closing';
import {
  isOwnRequest, pendingReasonLabel, rangeLabel, reasonLabel, requestChangeLabel,
} from '@/lib/correction';
import { dayLabel, shiftLabel } from '@/lib/schedule';
import { usePrompt } from '@/lib/usePrompt';
import { useOrgTerms } from '@/lib/useOrgTerms';

/** 서버 CorrectionRejectRequest.note @Size(max = 200)와 같게 */
const REJECT_NOTE_MAX_LENGTH = 200;

/**
 * 승인 대기 목록 (MANAGER 이상). 매장 설정과 관계없이 들어와 있는 대기 요청을 모두 보여 준다.
 * 매니저 본인 요청은 사장님만 승인할 수 있어서 승인 버튼 대신 안내를 보인다.
 * 승인·거절하면 onChanged로 알린다 (탭의 대기 건수 갱신)
 */
export function PendingCorrectionsPanel({ storeId, isOwner, myMemberId, tabs, onChanged }: {
  storeId: number;
  isOwner: boolean;
  myMemberId: number | null;
  tabs: React.ReactNode;
  onChanged: () => void;
}) {
  const terms = useOrgTerms();
  const handleError = useCorrectionErrorHandler();
  const [prompt, promptDialog] = usePrompt();
  const [requests, setRequests] = useState<CorrectionRequest[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<number | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let ignore = false;
    getPendingCorrections(storeId)
      .then((result) => !ignore && setRequests(result.requests))
      .catch((e: unknown) => {
        if (ignore) return;
        setError(handleError(e));
        setRequests([]);
      });
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, reloadKey]);

  const decide = async (request: CorrectionRequest, approve: boolean) => {
    let note: string | null = null;
    if (!approve) {
      const input = await prompt({
        title: `${request.memberName}님의 요청을 거절할까요?`,
        label: '거절 사유 (선택)',
        placeholder: `${terms.member}에게 보여요`,
        maxLength: REJECT_NOTE_MAX_LENGTH,
        confirmLabel: '거절',
      });
      if (input === null) return;
      note = input === '' ? null : input;
    }
    setError(null);
    setNotice(null);
    setBusyId(request.requestId);
    try {
      if (approve) await approveCorrection(storeId, request.requestId);
      else await rejectCorrection(storeId, request.requestId, note);
      setNotice(approve ? `${request.memberName}님의 요청을 승인해 반영했어요.` : `${request.memberName}님의 요청을 거절했어요.`);
      onChanged();
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusyId(null);
      setReloadKey((k) => k + 1);
    }
  };

  return (
    <Panel title="출퇴근 수정 승인 대기" action={tabs}>
      <div className="flex flex-col gap-4">
        {promptDialog}
        <FormError message={error} />
        {notice && <p role="status" className="text-sm text-violet-600">{notice}</p>}
        {requests === null && <p className="text-sm text-muted-foreground">불러오는 중...</p>}
        {requests?.length === 0 && <p className="text-sm text-muted-foreground">승인을 기다리는 요청이 없어요.</p>}
        {requests && requests.length > 0 && (
          <ul className="flex flex-col divide-y divide-border">
            {requests.map((r) => {
              const own = isOwnRequest(r, myMemberId);
              return (
                <li key={r.requestId} data-testid="pending-request" className="flex flex-col gap-2 py-4 first:pt-0 last:pb-0">
                  <div className="flex flex-wrap items-center gap-2 text-sm">
                    <span className="font-medium">{r.memberName}</span>
                    <span className="text-muted-foreground">{dayLabel(r.attributedDate)}</span>
                    <span className="text-xs text-muted-foreground">
                      {r.scheduledStartAt && r.scheduledEndAt ? `일정 ${shiftLabel(r.scheduledStartAt, r.scheduledEndAt)}` : '일정 외 근무'}
                    </span>
                    <span className="rounded-full bg-amber-500/15 px-2 py-0.5 text-xs font-medium text-amber-800 dark:text-amber-300">
                      {pendingReasonLabel(r.pendingReason, terms)}
                    </span>
                  </div>
                  <p className="tabular-nums text-sm">{requestChangeLabel(r)}</p>
                  {r.type === 'EDIT' && r.originalClockInAt && (
                    <p className="tabular-nums text-xs text-muted-foreground">
                      처음 찍은 시각 {rangeLabel(r.originalClockInAt, r.originalClockOutAt)}
                    </p>
                  )}
                  <p className="text-xs text-muted-foreground">
                    {reasonLabel(r.reasonCode, r.reasonText)} · 요청 {dateTimeLabel(r.requestedAt)}
                  </p>
                  <div className="flex flex-wrap items-center gap-2">
                    {own && !isOwner ? (
                      <span className="text-xs text-muted-foreground">본인 요청은 {terms.owner}만 승인할 수 있어요.</span>
                    ) : (
                      <button type="button" disabled={busyId !== null} className={buttonStyles.primarySmall}
                        onClick={() => void decide(r, true)}>
                        승인
                      </button>
                    )}
                    {!(own && !isOwner) && (
                      <button type="button" disabled={busyId !== null} className={buttonStyles.secondary}
                        onClick={() => void decide(r, false)}>
                        거절
                      </button>
                    )}
                  </div>
                </li>
              );
            })}
          </ul>
        )}
      </div>
    </Panel>
  );
}
