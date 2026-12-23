import { Fragment, useEffect, useState } from 'react';
import { Link } from 'react-router';
import { AlertTriangle, ChevronLeft, ChevronRight } from 'lucide-react';
import type { ErrorView } from '@/api/errorMessage';
import { getPayrollMonth, type PayrollMonth, type PayrollRow } from '@/api/payroll';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { LoadingBlock } from '@/components/ui/skeleton';
import { Stat, StatRow } from '@/components/ui/stat';
import { addMonths, monthLabel, monthOf } from '@/lib/calendar';
import {
  DEDUCTION_LABEL, EXCLUDED_ITEM_LABEL, NOTES, PAY_ITEM_LABEL, WARNING_LABEL, WORKFORCE_LABEL, lineFormula, lineNote,
  minutesLabel, wonLabel,
} from '@/lib/payroll';
import { seoulToday } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { MD_QUERY, useMediaQuery } from '@/lib/useMediaQuery';
import { josa } from '@/lib/orgTerms';
import { useOrgTerms } from '@/lib/useOrgTerms';

/** 사장님 인건비 표: 월 이동, 총 인건비(지급 총액 합), 직원별 예상 급여, 행을 누르면 계산 근거 */
export function LaborCostPanel({ storeId }: { storeId: number }) {
  const handleError = useApiErrorHandler();
  const [month, setMonth] = useState(() => monthOf(seoulToday()));
  const [data, setData] = useState<PayrollMonth | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    getPayrollMonth(storeId, month)
      .then((r) => !ignore && setData(r))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, month]);

  const moveTo = (target: string) => {
    setData(null);
    setError(null);
    setMonth(target);
  };

  return (
    <div className="flex flex-col gap-4">
      <div className="flex items-center gap-1">
        <button type="button" aria-label="이전 달" className={buttonStyles.secondary} onClick={() => moveTo(addMonths(month, -1))}>
          <ChevronLeft className="h-4 w-4" />
        </button>
        <span data-testid="payroll-month" className="min-w-24 text-center text-sm font-semibold tabular-nums">{monthLabel(month)}</span>
        <button type="button" aria-label="다음 달" className={buttonStyles.secondary} onClick={() => moveTo(addMonths(month, 1))}>
          <ChevronRight className="h-4 w-4" />
        </button>
      </div>
      <FormError message={error?.message} details={error?.details} />
      {data === null && !error && <LoadingBlock />}
      {data && <LaborCostTable storeId={storeId} data={data} />}
    </div>
  );
}

/**
 * 표 본문 (테스트용으로 분리). md(768px) 미만이면 표 대신 카드(이름 + 지급 총액 + 근무·실지급), 누르면 계산 근거.
 * useMediaQuery는 첫 렌더부터 실제 폭을 읽어 깜빡이지 않고, matchMedia가 없으면 표
 */
export function LaborCostTable({ storeId, data }: { storeId: number; data: PayrollMonth }) {
  const terms = useOrgTerms();
  const wide = useMediaQuery(MD_QUERY, true);
  const [open, setOpen] = useState<number | null>(null);
  const toggle = (memberId: number) => setOpen(open === memberId ? null : memberId);
  return (
    <div className="flex flex-col gap-4">
      {data.workforceSize === null && (
        <p role="alert" className="flex flex-wrap items-center gap-2 rounded-2xl bg-amber-500/10 px-4 py-3 text-sm text-amber-800 dark:text-amber-300">
          <AlertTriangle className="h-4 w-4" /> {WARNING_LABEL.WORKFORCE_SIZE_NOT_SET}.
          <Link to={`/stores/${storeId}/manage#pay-settings`} className="font-medium underline">{terms.org} 규모 고르기</Link>
        </p>
      )}
      <div className="flex flex-col gap-2">
        {/* 금액은 서버 값을 표시만 한다 (설계 3.4) */}
        <StatRow label={`${monthLabel(data.month)} 인건비`} columns={2}>
          <Stat label={`${monthLabel(data.month)} 총 인건비`} value={data.totals.grossPay} unit="원" tone="accent" />
          <Stat label="실지급 합" value={data.totals.netPay} unit="원" />
        </StatRow>
        <p className="text-xs text-muted-foreground">
          지급 총액 합 · {NOTES.employerInsurance} · 근태 기록 기준 예상
          {data.workforceSize && ` · ${WORKFORCE_LABEL[data.workforceSize]}`}
          {data.insuranceRatesProvisional && ' · 4대보험 잠정 요율'}
        </p>
      </div>
      {data.totals.membersWithoutWage > 0 && (
        <p className="text-sm text-amber-700 dark:text-amber-400">
          시급이 정해지지 않은 {terms.member} {data.totals.membersWithoutWage}명은 합계에 들어가지 않았어요.
        </p>
      )}

      {data.rows.length === 0 && <p className="text-sm text-muted-foreground">이 달에 근무한 {josa(terms.member, '이')} 없어요.</p>}
      {data.rows.length > 0 && !wide && (
        <ul className="flex flex-col divide-y divide-border" data-testid="labor-cards">
          {data.rows.map((row) => (
            <li key={row.memberId} data-testid="labor-card">
              <button type="button" aria-expanded={open === row.memberId} onClick={() => toggle(row.memberId)}
                className="flex w-full flex-col gap-1 py-3 text-left text-sm">
                <span className="flex items-start justify-between gap-2">
                  <span className="min-w-0">
                    <span className="font-medium">{row.memberName}</span>
                    {row.memberStatus === 'LEFT' && <span className="ml-1.5 text-xs text-muted-foreground">퇴사</span>}
                    <RowBadges row={row} />
                  </span>
                  {row.amounts
                    ? <span className="shrink-0 font-semibold tabular-nums">{wonLabel(row.amounts.grossPay)}</span>
                    : <span className="shrink-0 text-amber-700 dark:text-amber-400">시급을 정해 주세요</span>}
                </span>
                <span className="text-xs tabular-nums text-muted-foreground">
                  근무 {minutesLabel(row.workMinutes)}
                  {row.amounts && ` · 공제 ${wonLabel(row.amounts.totalDeduction)} · 실지급 ${wonLabel(row.amounts.netPay)}`}
                </span>
              </button>
              {open === row.memberId && <div className="pb-3"><RowDetail row={row} /></div>}
            </li>
          ))}
        </ul>
      )}
      {data.rows.length > 0 && wide && (
        <div className="overflow-x-auto">
          <table className="w-full min-w-[720px] text-sm">
            <thead className="text-left text-muted-foreground">
              <tr>
                <th className="py-2 font-medium">{terms.member}</th>
                <th className="py-2 text-right font-medium">근무</th>
                <th className="py-2 text-right font-medium">기본급</th>
                <th className="py-2 text-right font-medium">주휴</th>
                <th className="py-2 text-right font-medium">연장·야간·휴일</th>
                <th className="py-2 text-right font-medium">지급 총액</th>
                <th className="py-2 text-right font-medium">공제</th>
                <th className="py-2 text-right font-medium">실지급</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {data.rows.map((row) => (
                <Fragment key={row.memberId}>
                  <tr data-testid="labor-row" className="cursor-pointer hover:bg-foreground/5"
                    onClick={() => toggle(row.memberId)}>
                    <td className="py-2">
                      <span className="font-medium">{row.memberName}</span>
                      {row.memberStatus === 'LEFT' && <span className="ml-1.5 text-xs text-muted-foreground">퇴사</span>}
                      <RowBadges row={row} />
                    </td>
                    <td className="py-2 text-right tabular-nums">{minutesLabel(row.workMinutes)}</td>
                    {row.amounts ? (
                      <>
                        <td className="py-2 text-right tabular-nums">{wonLabel(row.amounts.basePay)}</td>
                        <td className="py-2 text-right tabular-nums">{wonLabel(row.amounts.weeklyHolidayPay)}</td>
                        <td className="py-2 text-right tabular-nums">
                          {wonLabel(row.amounts.overtimePay + row.amounts.nightPay + row.amounts.holidayPay)}
                        </td>
                        <td className="py-2 text-right font-medium tabular-nums">{wonLabel(row.amounts.grossPay)}</td>
                        <td className="py-2 text-right tabular-nums">{wonLabel(row.amounts.totalDeduction)}</td>
                        <td className="py-2 text-right font-semibold tabular-nums">{wonLabel(row.amounts.netPay)}</td>
                      </>
                    ) : (
                      <td colSpan={6} className="py-2 text-right text-amber-700 dark:text-amber-400">시급을 정해 주세요</td>
                    )}
                  </tr>
                  {open === row.memberId && (
                    <tr><td colSpan={8} className="pb-4"><RowDetail row={row} /></td></tr>
                  )}
                </Fragment>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <p className="text-xs text-muted-foreground">{NOTES.breakPlacement} {NOTES.weekly15Hours}</p>
    </div>
  );
}

function RowBadges({ row }: { row: PayrollRow }) {
  const badges: string[] = [];
  if (row.warnings.includes('BELOW_MINIMUM_WAGE')) badges.push('최저임금 미달');
  if (row.estimated) badges.push('추정 포함');
  if (row.warnings.includes('OVER_52_HOURS')) badges.push('주 52시간 초과');
  return badges.map((b) => (
    <span key={b} className="ml-1.5 rounded-full bg-amber-500/10 px-2 py-0.5 text-xs font-medium text-amber-700 dark:text-amber-400">{b}</span>
  ));
}

function RowDetail({ row }: { row: PayrollRow }) {
  return (
    <div className="flex flex-col gap-2 rounded-2xl bg-foreground/5 px-4 py-3 text-xs">
      <p className="text-muted-foreground">
        {DEDUCTION_LABEL[row.deductionType]} · 연장 {minutesLabel(row.overtimeMinutes)} · 야간 {minutesLabel(row.nightMinutes)}
        {' '}· 휴일 {minutesLabel(row.holidayMinutes + row.holidayOver8Minutes)} · 주휴 인정 {minutesLabel(row.weeklyHolidayMinutes)}
      </p>
      <ul className="flex flex-col gap-0.5 tabular-nums">
        {row.lines.map((l, i) => (
          <li key={i}>
            {PAY_ITEM_LABEL[l.item]}: {lineFormula(l)} = {wonLabel(l.amount)}
            {lineNote(l) && <span className="text-muted-foreground"> ({lineNote(l)})</span>}
          </li>
        ))}
      </ul>
      {row.warnings.length > 0 && (
        <ul className="flex flex-col gap-0.5 text-amber-700 dark:text-amber-400">
          {row.warnings.map((w) => <li key={w}>{WARNING_LABEL[w]}</li>)}
        </ul>
      )}
      {row.excludedItems.length > 0 && (
        <p className="text-muted-foreground">반영 안 된 항목: {row.excludedItems.map((i) => EXCLUDED_ITEM_LABEL[i]).join(', ')}</p>
      )}
    </div>
  );
}
