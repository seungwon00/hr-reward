import React, { useState } from 'react';
import { useNavigate } from 'react-router';
import { ApiError } from '@/api/client';
import { linkChild } from '@/api/guardian';
import { GuardianShell } from '@/components/guardian/guardian-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { linkRetryMessage } from '@/lib/guardian';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

/**
 * 자녀 연결: 학원에서 받은 10자리 코드 입력 (하이픈·공백·소문자 괜찮음). 실패는 이유와 상관없이 한 문구(G001),
 * 너무 많이 틀리면(429) 잠시 뒤 다시. 성공하면 그 자녀 화면으로
 */
export default function GuardianLinkPage() {
  const navigate = useNavigate();
  const handleError = useApiErrorHandler();
  const [code, setCode] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const submit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const child = await linkChild(code.trim());
      navigate(`/guardian/children/${child.studentId}`, { replace: true, state: { notice: `${child.name} 학생과 연결됐어요.` } });
    } catch (e) {
      setError(e instanceof ApiError && e.status === 429 ? linkRetryMessage(e.retryAfterSeconds) : handleError(e)?.message ?? null);
      setBusy(false);
    }
  };

  return (
    <GuardianShell current="children" title="자녀 연결" description="학원에서 받은 연결 코드를 입력하세요.">
      <form onSubmit={(e) => void submit(e)} className="flex max-w-md flex-col gap-3">
        <label htmlFor="link-code" className="text-sm font-medium">연결 코드 (10자리)</label>
        <input id="link-code" value={code} onChange={(e) => setCode(e.target.value)} autoComplete="one-time-code"
          autoCapitalize="characters" spellCheck={false} maxLength={30} placeholder="예: ABCDE-FGH23"
          aria-invalid={error !== null} aria-describedby="link-code-help"
          className="rounded-2xl border border-border bg-background px-4 py-3 font-mono text-lg tracking-widest" />
        <p id="link-code-help" className="text-xs text-muted-foreground">코드는 한 번만 쓸 수 있고, 기한이 지나면 학원에 새 코드를 요청하세요.</p>
        {error && <p role="alert" className="rounded-2xl bg-destructive/10 px-4 py-3 text-sm text-destructive">{error}</p>}
        <button type="submit" disabled={busy || code.trim() === ''} className={buttonStyles.primary}>
          {busy ? '연결 중...' : '연결하기'}
        </button>
      </form>
    </GuardianShell>
  );
}
