import { useEffect, useState } from 'react';
import { Link, Navigate, useParams } from 'react-router';
import { Printer } from 'lucide-react';
import { FORBIDDEN_MESSAGE, type ErrorView } from '@/api/errorMessage';
import { getStatement, type PayStatement } from '@/api/payroll';
import { PayStatementView } from '@/components/payroll/pay-statement-view';
import { AppShell } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { usePayrollAccess } from '@/lib/usePayrollAccess';

// 임금명세서 한 장 (사장님·본인·퇴사한 본인). 인쇄 버튼은 브라우저 인쇄(머리글·버튼은 인쇄에서 빠진다)
export default function PayStatementPage() {
  const params = useParams();
  const storeId = Number(params.storeId);
  const statementId = Number(params.statementId);
  const handleError = useApiErrorHandler();
  const { access, error: accessError } = usePayrollAccess(storeId);
  const [statement, setStatement] = useState<PayStatement | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const allowed = access.kind === 'owner' || access.kind === 'member' || access.kind === 'former';

  useEffect(() => {
    if (!allowed) return;
    let ignore = false;
    getStatement(storeId, statementId)
      .then((s) => !ignore && setStatement(s))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [allowed, handleError, storeId, statementId]);

  if (access.kind === 'none') return <Navigate to="/stores" replace state={{ alert: FORBIDDEN_MESSAGE }} />;
  const shown = accessError ?? error;
  return (
    <AppShell title="임금명세서"
      description={<Link to={`/stores/${storeId}/payroll`} className="text-violet-500 hover:underline">명세서 목록으로</Link>}>
      <FormError message={shown?.message} details={shown?.details} />
      {statement === null && !shown && <p className="text-muted-foreground">불러오는 중...</p>}
      {statement && (
        <>
          <div className="flex justify-end print:hidden">
            <button type="button" className={`${buttonStyles.secondary} flex items-center gap-2`} onClick={() => window.print()}>
              <Printer className="h-4 w-4" /> 인쇄하기
            </button>
          </div>
          <PayStatementView statement={statement} />
        </>
      )}
    </AppShell>
  );
}
