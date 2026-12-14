import { describe, expect, it } from 'vitest';
import type { PayStatement } from '@/api/payroll';
import { PayStatementView } from '@/components/payroll/pay-statement-view';
import { markup, textOf } from '@/test/markup';

// 서버 통합 테스트(PayStatementControllerTest)와 같은 숫자
const STATEMENT: PayStatement = {
  statementId: 3, storeName: '카페 한빛', employeeNumber: 42, memberName: '김직원',
  periodStart: '2026-12-01', periodEnd: '2026-12-31', payDate: '2027-01-10', issuedAt: '2027-01-05T10:00:00',
  cancelled: false, workforceSize: 'FIVE_OR_MORE', deductionType: 'BUSINESS_INCOME',
  hours: { workMinutes: 840, estimatedMinutes: 240, overtimeMinutes: 0, nightMinutes: 120, holidayMinutes: 0,
    holidayOver8Minutes: 0, weeklyHolidayMinutes: 0 },
  payItems: { basePay: 144480, weeklyHolidayPay: 0, overtimePay: 0, nightPay: 10320, holidayPay: 0 },
  grossPay: 154800,
  deductions: { incomeTax: 4640, localIncomeTax: 460, nationalPension: 0, healthInsurance: 0, longTermCare: 0,
    employmentInsurance: 0 },
  totalDeduction: 5100, netPay: 149700, estimated: true, insuranceRatesProvisional: false,
  excludedItems: ['PUBLIC_HOLIDAY_PAID_LEAVE', 'PART_TIME_OVERTIME_PREMIUM'],
  lines: [
    { item: 'BASE', minutes: 840, hourlyWage: 10320, multiplier: 1, base: null, rate: null, amount: 144480, note: '14시간 × 10,320원' },
    { item: 'NIGHT', minutes: 120, hourlyWage: 10320, multiplier: 0.5, base: null, rate: null, amount: 10320, note: '2시간 × 10,320원 × 0.5' },
    { item: 'INCOME_TAX', minutes: null, hourlyWage: null, multiplier: null, base: 154800, rate: 0.03, amount: 4640, note: '지급 총액 × 3%' },
    { item: 'LOCAL_INCOME_TAX', minutes: null, hourlyWage: null, multiplier: null, base: 4640, rate: 0.1, amount: 460, note: '소득세 × 10%' },
  ],
};

// 칸 하나(td)의 글자
const testIdText = (html: string, id: string) =>
  textOf(new RegExp(`data-testid="${id}"[^>]*>(.*?)</td>`, 's').exec(html)?.[1] ?? '');

// 표 전체의 글자. 칸 사이를 띄워 "기본급 144,480원"처럼 읽는다
const tableText = (html: string, id: string) =>
  textOf((new RegExp(`data-testid="${id}"[^>]*>(.*?)</table>`, 's').exec(html)?.[1] ?? '').replace(/<\/t[hd]>/g, ' '));

const lineRows = (html: string) =>
  [...html.matchAll(/<tr[^>]*data-testid="statement-line"[^>]*>(.*?)<\/tr>/gs)]
    .map((m) => [...m[1].matchAll(/<td[^>]*>(.*?)<\/td>/gs)].map((td) => textOf(td[1])));

describe('임금명세서 (시행령 제27조의2 기재사항)', () => {
  const html = markup(<PayStatementView statement={STATEMENT} />);

  it('① 성명·사원번호 ② 지급일 ③ 임금 총액 ⑥ 공제·실지급액', () => {
    expect(testIdText(html, 'member-name')).toBe('김직원');
    expect(testIdText(html, 'employee-number')).toBe('42');
    expect(testIdText(html, 'pay-date')).toBe('2027년 1월 10일');
    expect(testIdText(html, 'gross-pay')).toBe('154,800원');
    expect(testIdText(html, 'net-pay')).toBe('149,700원');
    const deductions = tableText(html, 'deductions');
    expect(deductions).toContain('소득세 4,640원');
    expect(deductions).toContain('지방소득세 460원');
    expect(deductions).toContain('공제 총액 5,100원');
  });

  it('④ 항목별 금액: 기본급과 0원이 아닌 가산만', () => {
    const items = tableText(html, 'pay-items');
    expect(items).toContain('기본급 144,480원');
    expect(items).toContain('야간근로 가산 10,320원');
    expect(items).not.toContain('연장근로 가산');
  });

  it('⑤ 계산 방법: 줄마다 시간 수·시급·배율, 근로·연장·야간·휴일 시간 수', () => {
    expect(lineRows(html)).toEqual([
      // 근거가 계산과 같은 말이면 비운다
      ['기본급', '14시간 × 10,320원', '144,480원', ''],
      ['야간근로 가산', '2시간 × 10,320원 × 0.5', '10,320원', ''],
      ['소득세', '154,800원 × 3%', '4,640원', '지급 총액 × 3%'],
      ['지방소득세', '4,640원 × 10%', '460원', '소득세 × 10%'],
    ]);
    const hours = tableText(html, 'statement-hours');
    expect(hours).toContain('근로시간 14시간');
    expect(hours).toContain('야간근로 2시간');
    expect(hours).toContain('연장근로 0시간');
    expect(hours).toContain('휴일근로 0시간');
  });

  it('주휴처럼 계산식을 더 알려 주는 줄은 근거를 보인다', () => {
    const weekly = markup(<PayStatementView statement={{ ...STATEMENT, lines: [{
      item: 'WEEKLY_HOLIDAY', minutes: 240, hourlyWage: 10320, multiplier: 1, base: null, rate: null, amount: 41280,
      note: '12/14~12/20 주 20시간 ÷ 40시간 × 8시간 = 4시간 × 10,320원',
    }] }} />);
    expect(lineRows(weekly)).toEqual([
      ['주휴수당', '4시간 × 10,320원', '41,280원', '12/14~12/20 주 20시간 ÷ 40시간 × 8시간 = 4시간 × 10,320원'],
    ]);
  });

  it('추정·반영 안 된 항목·3.3% 안내를 적는다', () => {
    const text = textOf(html);
    expect(text).toContain('퇴근 기록이 없는 근무 4시간은 일정 종료 시각까지 일한 것으로 추정해 넣었어요.');
    expect(text).toContain('반영 안 된 항목: 쉬는 공휴일의 유급휴일 임금, 단시간근로자 소정근로시간 초과 가산');
    expect(text).toContain('근로소득(4대보험)');
    expect(text).toContain('휴게는 가산 없는 시간에 쉰 것으로 계산해요.');
    expect(text).not.toContain('마감이 취소된 명세서');
  });

  it('공제 없음·취소된 명세서', () => {
    const other = textOf(markup(<PayStatementView statement={{
      ...STATEMENT, cancelled: true, estimated: false, deductionType: 'NONE', excludedItems: [],
      deductions: { ...STATEMENT.deductions, incomeTax: 0, localIncomeTax: 0 }, totalDeduction: 0, netPay: 154800,
      lines: STATEMENT.lines.slice(0, 2),
    }} />));
    expect(other).toContain('마감이 취소된 명세서예요');
    expect(other).toContain('공제 없음');
    expect(other).not.toContain('추정해 넣었어요');
    expect(other).not.toContain('반영 안 된 항목');
  });
});
