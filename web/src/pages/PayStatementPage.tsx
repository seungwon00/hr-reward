import { useEffect, useState } from 'react';
import { Link, Navigate, useParams } from 'react-router';
import { FORBIDDEN_MESSAGE, type ErrorView } from '@/api/errorMessage';
import { getStatement, type PayStatement } from '@/api/payroll';
import { PrintableStatement } from '@/components/payroll/printable-statement';
import { AppShell } from '@/components/ui/app-shell';
import { FormError } from '@/components/ui/auth-shared';
import { PageHeader } from '@/components/ui/page-header';
import { LoadingBlock } from '@/components/ui/skeleton';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { usePayrollAccess } from '@/lib/usePayrollAccess';

// 임금명세서 한 장 (사장님·본인·퇴사한 본인이 모두 이 화면). 인쇄 / PDF 저장은 브라우저 인쇄(머리글·버튼은 빠진다).
// 화면 용어(사장님/원장님 등)는 그 곳의 종류를 따른다: 지금 소속이면 내 매장 목록, 퇴사했으면 퇴사한 곳 목록의 type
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
  const storeType = access.kind === 'owner' || access.kind === 'member' ? access.store.type
    : access.kind === 'former' ? access.storeType : undefined;
  return (
    // 헤더만 공통 틀 (설계 3.1). 명세서 본문·인쇄(PrintableStatement)는 그대로이고, 헤더는 인쇄에서 빠진다(print:hidden)
    <AppShell storeType={storeType} header={<PageHeader
      eyebrow={<Link to={`/stores/${storeId}/payroll`} className="text-violet-500 hover:underline">명세서 목록으로</Link>}
      title="임금명세서" />}>
      <FormError message={shown?.message} details={shown?.details} />
      {statement === null && !shown && <LoadingBlock />}
      {statement && <PrintableStatement statement={statement} />}
    </AppShell>
  );
}
