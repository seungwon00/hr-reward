import React, { useState } from 'react';
import { useNavigate } from 'react-router';
import type { ErrorView } from '@/api/errorMessage';
import { changeMyPassword, deleteMyAccount, type StudentMe } from '@/api/studentAccount';
import { FormError, PasswordField } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { Section } from '@/components/ui/section';
import { useCurrentUser } from '@/lib/currentUser';
import { ORIGIN_LABEL, temporaryPasswordHint } from '@/lib/studentAccount';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';

export const STUDENT_ACCOUNT_SECTION_ID = 'student-account';

/**
 * 학생 본인의 계정: 학생이 직접 만든 계정(SELF)만 비밀번호 변경·계정 삭제를 한다.
 * 보호자가 만든 계정(GUARDIAN)은 보호자가 관리하므로 안내만. 성공하면 모든 기기에서 로그아웃되어 로그인 화면으로 간다
 */
export function StudentAccountPanel({ student }: { student: StudentMe }) {
  const me = useCurrentUser();
  return (
    <section id={STUDENT_ACCOUNT_SECTION_ID} className="scroll-mt-24">
      <Section title="학생 계정">
        <div className="flex flex-col gap-6" data-testid="student-account">
          <dl className="grid gap-x-4 gap-y-1 text-sm sm:grid-cols-[auto_1fr]">
            <dt className="text-muted-foreground">아이디</dt>
            <dd className="break-all">{me?.loginId ?? '-'}</dd>
            <dt className="text-muted-foreground">만든 사람</dt>
            <dd>{ORIGIN_LABEL[student.origin]}</dd>
          </dl>
          {student.manageable
            ? <><ChangePasswordForm /><DeleteAccountForm /></>
            : <p className="text-sm text-muted-foreground" data-testid="guardian-managed">
              보호자가 관리하는 계정이에요. 비밀번호를 바꾸거나 계정을 지우려면 보호자에게 부탁하세요.
            </p>}
        </div>
      </Section>
    </section>
  );
}

function ChangePasswordForm() {
  const navigate = useNavigate();
  const handleError = useApiErrorHandler();
  const [error, setError] = useState<ErrorView | null>(null);
  const [busy, setBusy] = useState(false);

  const submit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const next = String(form.get('newPassword') ?? '');
    if (next !== form.get('newPasswordConfirm')) {
      setError({ message: '새 비밀번호가 서로 달라요.', details: [] });
      return;
    }
    setError(null);
    setBusy(true);
    try {
      await changeMyPassword(String(form.get('currentPassword') ?? ''), next);
      temporaryPasswordHint.set(false);
      navigate('/login', { replace: true, state: { studentPasswordChanged: true } });
    } catch (e) {
      setError(handleError(e));
      setBusy(false);
    }
  };

  return (
    <form className="flex flex-col gap-3" onSubmit={submit} aria-label="비밀번호 바꾸기">
      <h3 className="text-sm font-semibold">비밀번호 바꾸기</h3>
      <PasswordField id="current-password" name="currentPassword" label="지금 비밀번호" autoComplete="current-password" required />
      <PasswordField id="new-password" name="newPassword" label="새 비밀번호 (8자 이상)" autoComplete="new-password" required />
      <PasswordField id="new-password-confirm" name="newPasswordConfirm" label="새 비밀번호 확인" autoComplete="new-password" required />
      <FormError message={error?.message} details={error?.details} />
      <p className="text-xs text-muted-foreground">바꾸면 이 기기를 포함한 모든 기기에서 로그아웃돼요.</p>
      <button type="submit" disabled={busy} className={`${buttonStyles.primary} self-start`}>비밀번호 바꾸기</button>
    </form>
  );
}

function DeleteAccountForm() {
  const navigate = useNavigate();
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [error, setError] = useState<ErrorView | null>(null);
  const [busy, setBusy] = useState(false);

  const submit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const password = String(new FormData(event.currentTarget).get('password') ?? '');
    if (!(await confirm({
      title: '학생 계정을 지울까요?',
      description: '지우면 되돌릴 수 없어요. 이 아이디로 다시 로그인할 수 없고, 다시 쓰려면 학원에서 새 코드를 받아 새로 만들어야 해요. 학원의 출석·포인트 기록은 그대로 남아요.',
      confirmLabel: '계정 지우기', danger: true,
    }))) return;
    setError(null);
    setBusy(true);
    try {
      await deleteMyAccount(password);
      temporaryPasswordHint.set(false);
      navigate('/login', { replace: true, state: { studentAccountDeleted: true } });
    } catch (e) {
      setError(handleError(e));
      setBusy(false);
    }
  };

  return (
    <form className="flex flex-col gap-3 border-t border-border pt-6" onSubmit={submit} aria-label="학생 계정 지우기">
      {confirmDialog}
      <h3 className="text-sm font-semibold">학생 계정 지우기</h3>
      <PasswordField id="delete-password" name="password" label="비밀번호 확인" autoComplete="current-password" required />
      <FormError message={error?.message} details={error?.details} />
      <button type="submit" disabled={busy} className={`${buttonStyles.danger} self-start`}>학생 계정 지우기</button>
    </form>
  );
}
