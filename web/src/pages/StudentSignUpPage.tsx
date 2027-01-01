import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router';
import { ApiError } from '@/api/client';
import { toErrorView, type ErrorView } from '@/api/errorMessage';
import { getSelfConsentForm, signUpStudent, type StudentAccountConsentForm } from '@/api/studentAccount';
import { Field, FormError, FormLayout, PasswordField } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { isValidLoginId, LOGIN_ID_RULE, normalizeLoginId } from '@/lib/studentAccount';

type Step = 'code' | 'account' | 'consent';

const STEP_TITLE: Record<Step, string> = {
  code: '1. 학원에서 받은 코드',
  account: '2. 아이디와 비밀번호',
  consent: '3. 안내 확인과 동의',
};

// 코드 확인 API가 따로 없어 코드는 마지막 제출 때 서버가 본다. 에러에 맞는 단계로 돌아간다
const STEP_OF_ERROR: Record<string, Step> = { L001: 'code', L003: 'account' };

/**
 * 만 14세 이상 학생이 학원에서 받은 학생 연결 코드로 학생 계정을 만든다 (로그인 전).
 * 코드 → 아이디·비밀번호 → 본인용 안내 문안(서버 본문 그대로) + 만 14세 확인 + 동의 → 가입 → 로그인 화면
 */
export default function StudentSignUpPage() {
  const navigate = useNavigate();
  const [step, setStep] = useState<Step>('code');
  const [code, setCode] = useState('');
  const [loginId, setLoginId] = useState('');
  const [password, setPassword] = useState('');
  const [passwordConfirm, setPasswordConfirm] = useState('');
  const [ageConfirmed, setAgeConfirmed] = useState(false);
  const [agreed, setAgreed] = useState(false);
  const [form, setForm] = useState<StudentAccountConsentForm | null>(null);
  const [formError, setFormError] = useState<string | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const loadForm = useCallback((ignored: () => boolean = () => false) =>
    getSelfConsentForm()
      .then((result) => !ignored() && setForm(result))
      .catch((e: unknown) => !ignored() && setFormError(toErrorView(e).message)), []);

  // 다시 불러오기(실패 후 재시도, 안내 변경): 이전 에러를 지우고 부른다
  const reloadForm = () => {
    setFormError(null);
    return loadForm();
  };

  useEffect(() => {
    let ignore = false;
    void loadForm(() => ignore);
    return () => {
      ignore = true;
    };
  }, [loadForm]);

  const go = (next: Step) => {
    setError(null);
    setStep(next);
  };

  const submitCode = (event: React.FormEvent) => {
    event.preventDefault();
    if (code.trim()) go('account');
  };

  const submitAccount = (event: React.FormEvent) => {
    event.preventDefault();
    if (!isValidLoginId(loginId)) {
      setError({ message: `아이디는 ${LOGIN_ID_RULE}로 정해 주세요.`, details: [] });
      return;
    }
    if (password !== passwordConfirm) {
      setError({ message: '비밀번호가 서로 달라요.', details: [] });
      return;
    }
    go('consent');
  };

  const submit = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!form || !ageConfirmed || !agreed) return;
    setError(null);
    setSubmitting(true);
    const id = normalizeLoginId(loginId);
    try {
      await signUpStudent({ code: code.trim(), loginId: id, password, selfAgeConfirmed: true, consentVersion: form.version });
    } catch (e) {
      setError(toErrorView(e));
      setSubmitting(false);
      if (e instanceof ApiError) {
        const back = STEP_OF_ERROR[e.code];
        if (back) setStep(back);
        // 안내가 바뀌었으면 새 문안을 보여 주고 다시 동의받는다
        if (e.code === 'L007') {
          setAgreed(false);
          setForm(null);
          await reloadForm();
        }
      }
      return;
    }
    navigate('/login', { replace: true, state: { studentSignedUp: id } });
  };

  const normalized = normalizeLoginId(loginId);

  return (
    <FormLayout title="학생 계정 만들기"
      description="만 14세 이상 학생이 학원에서 받은 코드로 직접 만들어요. 만 14세 미만이면 보호자가 보호자 화면에서 만들어 줘요.">
      <ol className="flex flex-wrap gap-2 text-xs text-muted-foreground" aria-label="가입 단계">
        {(Object.keys(STEP_TITLE) as Step[]).map((s) => (
          <li key={s} aria-current={s === step ? 'step' : undefined}
            className={s === step ? 'font-semibold text-foreground' : undefined}>{STEP_TITLE[s]}</li>
        ))}
      </ol>

      {step === 'code' && (
        <form className="flex flex-col gap-4" onSubmit={submitCode} aria-label={STEP_TITLE.code}>
          <Field id="student-code" name="code" label="학생 연결 코드" value={code} onChange={(e) => setCode(e.target.value)}
            placeholder="예: ABCDE-23456" autoComplete="off" autoCapitalize="characters" spellCheck={false} required />
          <FormError message={error?.message} details={error?.details} />
          <button type="submit" className={buttonStyles.primary} disabled={!code.trim()}>다음</button>
        </form>
      )}

      {step === 'account' && (
        <form className="flex flex-col gap-4" onSubmit={submitAccount} aria-label={STEP_TITLE.account}>
          <div className="flex flex-col gap-1">
            <Field id="student-login-id" name="loginId" label={`아이디 (${LOGIN_ID_RULE})`} value={loginId}
              onChange={(e) => setLoginId(e.target.value)} autoComplete="username" autoCapitalize="none" spellCheck={false} required />
            {loginId && normalized !== loginId && (
              <p className="text-xs text-muted-foreground" data-testid="login-id-preview">{normalized}(으)로 만들어요.</p>
            )}
          </div>
          <PasswordField id="student-password" name="password" label="비밀번호 (8자 이상)" value={password}
            onChange={(e) => setPassword(e.target.value)} autoComplete="new-password" required />
          <PasswordField id="student-password-confirm" name="passwordConfirm" label="비밀번호 확인" value={passwordConfirm}
            onChange={(e) => setPasswordConfirm(e.target.value)} autoComplete="new-password" required />
          <FormError message={error?.message} details={error?.details} />
          <div className="flex gap-2">
            <button type="button" className={buttonStyles.secondary} onClick={() => go('code')}>이전</button>
            <button type="submit" className={`${buttonStyles.primary} flex-1`}>다음</button>
          </div>
        </form>
      )}

      {step === 'consent' && (
        <form className="flex flex-col gap-4" onSubmit={(e) => void submit(e)} aria-label={STEP_TITLE.consent}>
          {!form && !formError && <p className="text-sm text-muted-foreground">안내를 불러오는 중이에요.</p>}
          {formError && (
            <div className="flex flex-col gap-2">
              <FormError message={formError} />
              <button type="button" className={`${buttonStyles.secondary} self-start`} onClick={() => void reloadForm()}>다시 불러오기</button>
            </div>
          )}
          {form && (
            <article className="flex flex-col gap-3 rounded-2xl border border-border p-4 text-sm" data-testid="student-consent-text">
              <h2 className="font-semibold">{form.title}</h2>
              <div>
                <h3 className="font-medium">모으는 정보</h3>
                <ul className="list-disc pl-5">{form.items.map((item) => <li key={item}>{item}</li>)}</ul>
              </div>
              <div><h3 className="font-medium">쓰는 곳</h3><p>{form.purpose}</p></div>
              <div><h3 className="font-medium">보관 기간</h3><p>{form.retention}</p></div>
              <div><h3 className="font-medium">동의를 거두려면</h3><p>{form.withdrawal}</p></div>
            </article>
          )}
          <label className="flex items-center gap-2 text-sm">
            <input type="checkbox" checked={ageConfirmed} onChange={(e) => setAgeConfirmed(e.target.checked)} />
            만 14세 이상이에요.
          </label>
          <label className="flex items-center gap-2 text-sm">
            <input type="checkbox" checked={agreed} disabled={!form} onChange={(e) => setAgreed(e.target.checked)} />
            위 안내를 읽고 동의해요.
          </label>
          <FormError message={error?.message} details={error?.details} />
          <div className="flex gap-2">
            <button type="button" className={buttonStyles.secondary} onClick={() => go('account')}>이전</button>
            <button type="submit" className={`${buttonStyles.primary} flex-1`} disabled={!form || !ageConfirmed || !agreed || submitting}>
              {submitting ? '만드는 중...' : '학생 계정 만들기'}
            </button>
          </div>
        </form>
      )}

      <p className="text-center text-sm text-muted-foreground">
        이미 학생 계정이 있나요? <a href="/login" onClick={(e) => { e.preventDefault(); navigate('/login'); }}
          className="text-violet-500 hover:underline">로그인</a>
      </p>
    </FormLayout>
  );
}
