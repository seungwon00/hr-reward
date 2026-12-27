import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { getChildConsentForm, grantChildConsent, withdrawChildConsent, type ChildConsentForm } from '@/api/guardian';
import type { ErrorView } from '@/api/errorMessage';
import { GuardianShell } from '@/components/guardian/guardian-shell';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { LoadingBlock } from '@/components/ui/skeleton';
import { monthDay, withdrawWarning } from '@/lib/guardian';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';
import { ConsentFormDocument } from '@/pages/ConsentFormPage';

/**
 * 보호자 앱 동의·철회 (설계 8.2·8.4): 학원이 인쇄하는 동의서와 같은 문안을 보여 주고 동의(서면 동의의 보강)를 받는다.
 * 철회는 되돌리기 어려워 두 번 확인한다. 파기 예정일은 서버 응답 날짜를 그대로 보여 준다
 */
export default function GuardianConsentPage() {
  const studentId = Number(useParams().studentId);
  const navigate = useNavigate();
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [form, setForm] = useState<ChildConsentForm | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let ignore = false;
    getChildConsentForm(studentId)
      .then((result) => !ignore && setForm(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, studentId]);

  const grant = async () => {
    if (!form) return;
    setBusy(true);
    setError(null);
    try {
      setForm(await grantChildConsent(studentId, form.consentVersion));
      setNotice('동의를 기록했어요.');
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  const withdraw = async () => {
    if (!form) return;
    if (!(await confirm({ title: '보호자 동의를 철회할까요?', description: withdrawWarning(form.graceDays), confirmLabel: '다음', danger: true }))) return;
    if (!(await confirm({
      title: '정말 철회할까요?',
      description: `${form.studentName} 학생의 태블릿 출석과 포인트가 지금 멈춰요. 학원과 연결된 다른 보호자에게도 철회가 알려져요.`,
      confirmLabel: '동의 철회', danger: true,
    }))) return;
    setBusy(true);
    setError(null);
    try {
      const child = await withdrawChildConsent(studentId);
      navigate('/guardian', {
        replace: true,
        state: { notice: `동의를 철회했어요${child.purgeAfter ? ` · ${monthDay(child.purgeAfter)} 파기 예정` : ''}` },
      });
    } catch (e) {
      setError(handleError(e));
      setBusy(false);
    }
  };

  return (
    <GuardianShell current="children" title="보호자 동의" eyebrow={form ? `${form.academyName} · ${form.studentName}` : undefined}>
      {confirmDialog}
      <Link to={`/guardian/children/${studentId}`} className="text-sm text-violet-500 hover:underline">자녀 화면으로</Link>
      {notice && <p role="status" className="rounded-2xl bg-violet-500/10 px-4 py-3 text-sm text-violet-600">{notice}</p>}
      <FormError message={error?.message} details={error?.details} />
      {!form && !error && <LoadingBlock lines={6} />}
      {form && (
        <>
          <p className="text-sm" data-testid="my-consent">
            {form.myConsent
              ? `${monthDay(form.myConsent.agreedAt)}에 앱으로 동의했어요${form.myConsent.upToDate ? '' : ' (예전 동의서)'}`
              : '아직 앱으로 동의하지 않았어요. 학원에 낸 서면 동의는 그대로 유효해요.'}
          </p>
          <ConsentFormDocument form={form} signature="print" />
          <div className="flex flex-wrap gap-2">
            {!form.myConsent?.upToDate && (
              <button type="button" disabled={busy} className={buttonStyles.primary} onClick={() => void grant()}>위 내용에 동의합니다</button>
            )}
            <button type="button" disabled={busy} className={buttonStyles.danger} onClick={() => void withdraw()}>동의 철회</button>
          </div>
        </>
      )}
    </GuardianShell>
  );
}
