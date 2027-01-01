import { useCallback, useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router';
import { ChevronRight } from 'lucide-react';
import { getChildAttendance, getChildCoupons, getChildPoints, getChildren, unlinkChild, type GuardianChild } from '@/api/guardian';
import type { ErrorView } from '@/api/errorMessage';
import { ChildAttendanceCalendar } from '@/components/guardian/child-attendance';
import { ChildNotices } from '@/components/guardian/child-notices';
import { ChildRewards } from '@/components/guardian/child-rewards';
import { GuardianShell } from '@/components/guardian/guardian-shell';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { canOpenChild, todayLabel, unreadTotal } from '@/lib/guardian';
import { seoulToday } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';

// 자녀 홈: 오늘 등원·하원, 출석 달력, 포인트·쿠폰, 보호자 동의, 연결 해제
export default function GuardianChildPage() {
  const studentId = Number(useParams().studentId);
  const navigate = useNavigate();
  const notice = (useLocation().state as { notice?: string } | null)?.notice;
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [children, setChildren] = useState<GuardianChild[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let ignore = false;
    getChildren()
      .then((result) => !ignore && setChildren(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError]);

  const loadAttendance = useCallback((month: string) => getChildAttendance(studentId, month), [studentId]);
  const loadPoints = useCallback(() => getChildPoints(studentId), [studentId]);
  const loadCoupons = useCallback(() => getChildCoupons(studentId), [studentId]);

  const child = children?.find((c) => c.studentId === studentId);
  const today = seoulToday();

  const unlink = async () => {
    if (!child || !(await confirm({
      title: `${child.name} 학생과 연결을 해제할까요?`,
      description: '이 계정에서 자녀의 출석·포인트를 더 볼 수 없어요. 다시 연결하려면 학원에 새 코드를 요청해야 해요.',
      confirmLabel: '연결 해제', danger: true,
    }))) return;
    setBusy(true);
    try {
      await unlinkChild(studentId);
      navigate('/guardian', { replace: true, state: { notice: `${child.name} 학생과 연결을 해제했어요.` } });
    } catch (e) {
      setError(handleError(e));
      setBusy(false);
    }
  };

  return (
    <GuardianShell current="children" title={child?.name ?? '자녀'} eyebrow={child?.academyName}
      unread={children ? unreadTotal(children) : undefined}>
      {confirmDialog}
      {notice && <p role="status" className="rounded-2xl bg-violet-500/10 px-4 py-3 text-sm text-violet-600">{notice}</p>}
      <FormError message={error?.message} details={error?.details} />
      {children === null && !error && <LoadingBlock lines={4} />}
      {children && (!child || !canOpenChild(child)) && (
        <p className="text-sm text-muted-foreground" data-testid="child-missing">
          자녀 정보를 찾을 수 없어요. 연결이 해제됐거나 보관 기간이 끝났을 수 있어요. <Link to="/guardian" className="text-violet-500 hover:underline">내 자녀로</Link>
        </p>
      )}
      {child && canOpenChild(child) && (
        <>
          <Section title="오늘">
            <p data-testid="child-today">{child.status === 'LEFT' ? '퇴원한 학생이에요. 지난 기록만 볼 수 있어요.' : todayLabel(child.today)}</p>
          </Section>
          <ChildNotices studentId={studentId} today={today} canSend={child.status === 'ACTIVE'} />
          <ChildAttendanceCalendar today={today} load={loadAttendance} />
          <ChildRewards loadPoints={loadPoints} loadCoupons={loadCoupons} />
          <Section title="보호자">
            <div className="flex flex-col gap-2">
              <Link to={`/guardian/children/${studentId}/consent`}
                className="flex items-center justify-between rounded-2xl border border-border px-4 py-3 text-sm hover:bg-foreground/5">
                동의서 보기 · 동의 철회 <ChevronRight className="h-4 w-4 text-muted-foreground" aria-hidden="true" />
              </Link>
              <button type="button" disabled={busy} className={`${buttonStyles.secondary} self-start`} onClick={() => void unlink()}>
                연결 해제
              </button>
            </div>
          </Section>
        </>
      )}
    </GuardianShell>
  );
}
