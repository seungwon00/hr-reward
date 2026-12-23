import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { ApiError } from '@/api/client';
import { PAYROLL_HIDDEN } from '@/api/errorMessage';
import { getMyPayroll, type PayrollRow } from '@/api/payroll';
import { monthLabel, monthOf } from '@/lib/calendar';
import {
  EXCLUDED_ITEM_LABEL, NOTES, PAY_ITEM_LABEL, WARNING_LABEL, deductionNote, lineFormula, minutesLabel, wonLabel,
} from '@/lib/payroll';
import { seoulToday } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { Section } from '@/components/ui/section';

/**
 * 이번 달 예상 급여 (직원·매니저, 근무 화면). 매장이 공개를 끄면(Y004) 또는 시급이 없으면 카드를 그리지 않는다.
 * 근태 기록 기준 예상이라 안내 문구를 항상 붙이고, 추정·반영 안 된 항목·공제 방식 안내를 보인다
 */
export function MyPayrollCard({ storeId, refreshKey }: { storeId: number; refreshKey: number }) {
  const handleError = useApiErrorHandler();
  const month = monthOf(seoulToday());
  const [row, setRow] = useState<PayrollRow | null>(null);

  useEffect(() => {
    let ignore = false;
    getMyPayroll(storeId, month)
      .then((r) => !ignore && setRow(r))
      .catch((e: unknown) => {
        if (ignore) return;
        // 공개가 꺼진 매장은 조용히 숨긴다
        if (!(e instanceof ApiError && e.code === PAYROLL_HIDDEN)) handleError(e);
        setRow(null);
      });
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, month, refreshKey]);

  if (!row) return null;
  return <MyPayrollContent storeId={storeId} month={month} row={row} />;
}

/** 카드 내용 (테스트·미리보기용으로 분리). 금액이 없으면(시급 미설정) 그리지 않는다 */
export function MyPayrollContent({ storeId, month, row }: { storeId: number; month: string; row: PayrollRow }) {
  if (!row.amounts) return null;
  const a = row.amounts;
  const headline = row.deductionType === 'NONE' ? a.grossPay : a.netPay;
  const note = deductionNote(row.deductionType);
  const premiums = a.overtimePay + a.nightPay + a.holidayPay;

  return (
    <Section title={`${monthLabel(month)} 예상 급여`}
      action={<Link to={`/stores/${storeId}/payroll`} className="text-sm font-medium text-violet-600 hover:underline">명세서 보기</Link>}>
      <div data-testid="my-payroll" className="flex flex-col gap-3">
        <p className="text-2xl font-semibold tabular-nums" data-testid="my-payroll-amount">
          {wonLabel(headline)}
          <span className="ml-2 text-sm font-normal text-muted-foreground">
            {row.deductionType === 'NONE' ? '지급 총액' : row.deductionType === 'BUSINESS_INCOME' ? '실지급 (원천징수 예상액 공제)' : '실지급 (근사치)'}
          </span>
        </p>
        <p className="text-sm text-muted-foreground">{NOTES.estimate}</p>
        {row.estimated && (
          <p data-testid="my-payroll-estimated" className="text-sm text-amber-700 dark:text-amber-400">
            {WARNING_LABEL.MISSING_CLOCK_OUT_ESTIMATED} (추정 {minutesLabel(row.estimatedMinutes)})
          </p>
        )}
        {row.warnings.includes('WEEKLY_HOLIDAY_PENDING') && (
          <p className="text-sm text-muted-foreground">{WARNING_LABEL.WEEKLY_HOLIDAY_PENDING}</p>
        )}

        <details className="rounded-2xl border border-border px-4 py-3">
          <summary className="cursor-pointer text-sm font-medium">자세히 보기 · 근무 {minutesLabel(row.workMinutes)}</summary>
          <div className="mt-3 flex flex-col gap-3 text-sm">
            <dl className="grid grid-cols-2 gap-x-4 gap-y-1 tabular-nums">
              <dt className="text-muted-foreground">{PAY_ITEM_LABEL.BASE}</dt><dd className="text-right">{wonLabel(a.basePay)}</dd>
              <dt className="text-muted-foreground">{PAY_ITEM_LABEL.WEEKLY_HOLIDAY}</dt><dd className="text-right">{wonLabel(a.weeklyHolidayPay)}</dd>
              {premiums > 0 && (
                <>
                  <dt className="text-muted-foreground">연장·야간·휴일 가산</dt><dd className="text-right">{wonLabel(premiums)}</dd>
                </>
              )}
              <dt className="text-muted-foreground">지급 총액</dt><dd className="text-right font-medium">{wonLabel(a.grossPay)}</dd>
              {a.totalDeduction > 0 && (
                <>
                  <dt className="text-muted-foreground">공제</dt><dd className="text-right">−{wonLabel(a.totalDeduction)}</dd>
                </>
              )}
            </dl>
            <ul className="flex flex-col gap-1 text-xs text-muted-foreground">
              {row.lines.map((l, i) => (
                <li key={i} className="tabular-nums">{PAY_ITEM_LABEL[l.item]}: {lineFormula(l)} = {wonLabel(l.amount)}</li>
              ))}
            </ul>
            {row.excludedItems.length > 0 && (
              <p data-testid="my-payroll-excluded" className="text-xs text-muted-foreground">
                반영 안 된 항목: {row.excludedItems.map((i) => EXCLUDED_ITEM_LABEL[i]).join(', ')}
              </p>
            )}
            <p className="text-xs text-muted-foreground">{NOTES.breakPlacement} {NOTES.weekly15Hours}</p>
            {note && <p className="text-xs text-muted-foreground">{note}</p>}
          </div>
        </details>
      </div>
    </Section>
  );
}
