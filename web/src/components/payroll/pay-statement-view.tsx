import type { PayItem, PayStatement } from '@/api/payroll';
import { dateTimeLabel } from '@/lib/closing';
import {
  DEDUCTION_LABEL, EXCLUDED_ITEM_LABEL, NOTES, PAY_ITEM_LABEL, WORKFORCE_LABEL, dateLabel, deductionNote,
  isDeductionItem, lineFormula, lineNote, minutesLabel, periodLabel, wonLabel,
} from '@/lib/payroll';
import { useOrgTerms } from '@/lib/useOrgTerms';

const PAY_ROWS: { item: PayItem | 'HOLIDAY_ALL'; label: string; amount: (s: PayStatement) => number }[] = [
  { item: 'BASE', label: PAY_ITEM_LABEL.BASE, amount: (s) => s.payItems.basePay },
  { item: 'WEEKLY_HOLIDAY', label: PAY_ITEM_LABEL.WEEKLY_HOLIDAY, amount: (s) => s.payItems.weeklyHolidayPay },
  { item: 'OVERTIME', label: PAY_ITEM_LABEL.OVERTIME, amount: (s) => s.payItems.overtimePay },
  { item: 'NIGHT', label: PAY_ITEM_LABEL.NIGHT, amount: (s) => s.payItems.nightPay },
  { item: 'HOLIDAY_ALL', label: '휴일근로 가산', amount: (s) => s.payItems.holidayPay },
];

const DEDUCTION_ROWS: { label: string; amount: (s: PayStatement) => number }[] = [
  { label: PAY_ITEM_LABEL.INCOME_TAX, amount: (s) => s.deductions.incomeTax },
  { label: PAY_ITEM_LABEL.LOCAL_INCOME_TAX, amount: (s) => s.deductions.localIncomeTax },
  { label: PAY_ITEM_LABEL.NATIONAL_PENSION, amount: (s) => s.deductions.nationalPension },
  { label: PAY_ITEM_LABEL.HEALTH_INSURANCE, amount: (s) => s.deductions.healthInsurance },
  { label: PAY_ITEM_LABEL.LONG_TERM_CARE, amount: (s) => s.deductions.longTermCare },
  { label: PAY_ITEM_LABEL.EMPLOYMENT_INSURANCE, amount: (s) => s.deductions.employmentInsurance },
];

const TH = 'border border-border px-3 py-2 text-left font-medium bg-foreground/5 print:bg-transparent';
const TD = 'border border-border px-3 py-2';
const TD_NUM = `${TD} text-right tabular-nums`;

/**
 * 임금명세서 (근로기준법 제48조 제2항, 시행령 제27조의2 기재사항).
 * ① 성명·사원번호 ② 지급일 ③ 임금 총액 ④ 항목별 금액 ⑤ 계산 방법(시간 수 포함) ⑥ 공제 항목별 금액·실지급액.
 * 인쇄하면 화면 장식 없이 이 문서만 나오도록 테두리 표로 그린다
 */
export function PayStatementView({ statement: s }: { statement: PayStatement }) {
  const terms = useOrgTerms();
  const payRows = PAY_ROWS.filter((r) => r.item === 'BASE' || r.amount(s) > 0);
  const deductionRows = DEDUCTION_ROWS.filter((r) => r.amount(s) > 0);
  const payLines = s.lines.filter((l) => !isDeductionItem(l.item));
  const deductionLines = s.lines.filter((l) => isDeductionItem(l.item));
  const note = deductionNote(s.deductionType);

  return (
    <article data-testid="pay-statement" className="flex flex-col gap-5 text-sm print:text-xs">
      <header className="flex flex-col gap-1 text-center">
        <h2 className="text-xl font-semibold">임금명세서</h2>
        <p className="text-muted-foreground print:text-foreground">{s.storeName} · {periodLabel(s.periodStart, s.periodEnd)}</p>
        {s.cancelled && (
          <p role="alert" className="font-medium text-destructive">마감이 취소된 명세서예요. {terms.member}에게는 보이지 않아요.</p>
        )}
      </header>

      <table className="w-full border-collapse">
        <tbody>
          <tr>
            <th className={TH}>성명</th><td className={TD} data-testid="member-name">{s.memberName}</td>
            <th className={TH}>사원번호</th><td className={TD} data-testid="employee-number">{s.employeeNumber}</td>
          </tr>
          <tr>
            <th className={TH}>임금 지급일</th><td className={TD} data-testid="pay-date">{dateLabel(s.payDate)}</td>
            <th className={TH}>발행</th><td className={TD}>{dateTimeLabel(s.issuedAt)}</td>
          </tr>
          <tr>
            <th className={TH}>{terms.org} 규모</th><td className={TD}>{WORKFORCE_LABEL[s.workforceSize]}</td>
            <th className={TH}>공제 방식</th><td className={TD}>{DEDUCTION_LABEL[s.deductionType]}</td>
          </tr>
        </tbody>
      </table>

      <section className="flex flex-col gap-2">
        <h3 className="font-semibold">근로시간</h3>
        <table className="w-full border-collapse" data-testid="statement-hours">
          <tbody>
            <tr>
              <th className={TH}>근로시간</th><td className={TD_NUM}>{minutesLabel(s.hours.workMinutes)}</td>
              <th className={TH}>주휴 인정</th><td className={TD_NUM}>{minutesLabel(s.hours.weeklyHolidayMinutes)}</td>
            </tr>
            <tr>
              <th className={TH}>연장근로</th><td className={TD_NUM}>{minutesLabel(s.hours.overtimeMinutes)}</td>
              <th className={TH}>야간근로</th><td className={TD_NUM}>{minutesLabel(s.hours.nightMinutes)}</td>
            </tr>
            <tr>
              <th className={TH}>휴일근로</th>
              <td className={TD_NUM}>{minutesLabel(s.hours.holidayMinutes + s.hours.holidayOver8Minutes)}</td>
              <th className={TH}>추정 포함</th>
              <td className={TD_NUM}>{s.estimated ? minutesLabel(s.hours.estimatedMinutes) : '없음'}</td>
            </tr>
          </tbody>
        </table>
      </section>

      <div className="grid gap-4 sm:grid-cols-2 print:grid-cols-2">
        <section className="flex flex-col gap-2">
          <h3 className="font-semibold">지급 항목</h3>
          <table className="w-full border-collapse" data-testid="pay-items">
            <tbody>
              {payRows.map((r) => (
                <tr key={r.item}><th className={TH}>{r.label}</th><td className={TD_NUM}>{wonLabel(r.amount(s))}</td></tr>
              ))}
              <tr><th className={TH}>임금 총액</th><td className={`${TD_NUM} font-semibold`} data-testid="gross-pay">{wonLabel(s.grossPay)}</td></tr>
            </tbody>
          </table>
        </section>
        <section className="flex flex-col gap-2">
          <h3 className="font-semibold">공제 항목</h3>
          <table className="w-full border-collapse" data-testid="deductions">
            <tbody>
              {deductionRows.length === 0 && <tr><td className={TD} colSpan={2}>공제 없음</td></tr>}
              {deductionRows.map((r) => (
                <tr key={r.label}><th className={TH}>{r.label}</th><td className={TD_NUM}>{wonLabel(r.amount(s))}</td></tr>
              ))}
              <tr><th className={TH}>공제 총액</th><td className={TD_NUM}>{wonLabel(s.totalDeduction)}</td></tr>
              <tr><th className={TH}>실지급액</th><td className={`${TD_NUM} font-semibold`} data-testid="net-pay">{wonLabel(s.netPay)}</td></tr>
            </tbody>
          </table>
        </section>
      </div>

      <section className="flex flex-col gap-2">
        <h3 className="font-semibold">계산 방법</h3>
        <table className="w-full border-collapse" data-testid="statement-lines">
          <thead>
            <tr><th className={TH}>항목</th><th className={TH}>계산</th><th className={`${TH} text-right`}>금액</th><th className={TH}>근거</th></tr>
          </thead>
          <tbody>
            {[...payLines, ...deductionLines].map((l, i) => (
              <tr key={i} data-testid="statement-line">
                <td className={TD}>{PAY_ITEM_LABEL[l.item]}</td>
                <td className={`${TD} tabular-nums`}>{lineFormula(l)}</td>
                <td className={TD_NUM}>{wonLabel(l.amount)}</td>
                <td className={`${TD} text-muted-foreground print:text-foreground`}>{lineNote(l)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </section>

      <footer className="flex flex-col gap-1 text-xs text-muted-foreground print:text-foreground">
        {s.estimated && (
          <p data-testid="estimated-note">
            퇴근 기록이 없는 근무 {minutesLabel(s.hours.estimatedMinutes)}은 일정 종료 시각까지 일한 것으로 추정해 넣었어요.
          </p>
        )}
        {s.excludedItems.length > 0 && (
          <p data-testid="excluded-note">
            반영 안 된 항목: {s.excludedItems.map((i) => EXCLUDED_ITEM_LABEL[i]).join(', ')}
          </p>
        )}
        {note && <p>{note}</p>}
        {s.insuranceRatesProvisional && <p>그 해 4대보험 요율이 확정 전이라 잠정 요율로 계산했어요.</p>}
        <p>{NOTES.breakPlacement} 연장·야간·휴일 가산은 기본급(100%) 위에 붙는 가산분만 적었어요.</p>
      </footer>
    </article>
  );
}
