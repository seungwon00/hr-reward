import { useEffect } from 'react';
import { Printer } from 'lucide-react';
import type { PayStatement } from '@/api/payroll';
import { PayStatementView } from '@/components/payroll/pay-statement-view';
import { buttonStyles } from '@/components/ui/button-styles';
import { statementFileTitle } from '@/lib/payroll';

/**
 * 명세서 한 장 + 인쇄 / PDF 저장 (서버 PDF가 아니라 브라우저 인쇄). 사장님·직원·퇴사자가 같은 화면을 쓴다.
 * 보는 동안 문서 제목을 "임금명세서_{성명}_{YYYY-MM}"으로 바꿔 PDF 기본 파일 이름이 되게 하고, 떠나면 되돌린다
 */
export function PrintableStatement({ statement }: { statement: PayStatement }) {
  const title = statementFileTitle(statement);
  useEffect(() => {
    const previous = document.title;
    document.title = title;
    return () => {
      document.title = previous;
    };
  }, [title]);

  return (
    <>
      <div className="flex flex-col items-end gap-1 print:hidden">
        <button type="button" className={`${buttonStyles.secondary} flex items-center gap-2`} onClick={() => window.print()}>
          <Printer className="h-4 w-4" /> 인쇄 / PDF 저장
        </button>
        <p data-testid="pdf-hint" className="text-xs text-muted-foreground">
          인쇄 창에서 &apos;PDF로 저장&apos;을 고르면 파일로 받을 수 있어요
        </p>
      </div>
      <PayStatementView statement={statement} />
    </>
  );
}
