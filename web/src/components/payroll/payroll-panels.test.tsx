import { describe, expect, it } from 'vitest';
import type { HourlyWage, PayrollMonth } from '@/api/payroll';
import type { MyStore } from '@/api/store';
import { PayrollWarnings } from '@/components/attendance/closing-panel';
import { LaborCostTable } from '@/components/payroll/labor-cost-panel';
import { WageRows } from '@/components/payroll/wage-panel';
import { StoreGroupTabs, StoreNav } from '@/components/store/store-nav';
import { FormerStores } from '@/pages/StoreSelectPage';
import { hrefs, markup, textOf } from '@/test/markup';

const MONTH: PayrollMonth = {
  month: '2026-12', workforceSize: null, insuranceRatesProvisional: false,
  totals: { grossPay: 41280, totalDeduction: 0, netPay: 41280, membersWithoutWage: 1 },
  rows: [
    {
      memberId: 7, memberName: '김직원', memberStatus: 'ACTIVE', deductionType: 'NONE', workMinutes: 240,
      estimatedMinutes: 0, overtimeMinutes: 0, nightMinutes: 0, holidayMinutes: 0, holidayOver8Minutes: 0,
      weeklyHolidayMinutes: 0, estimated: false,
      amounts: { basePay: 41280, weeklyHolidayPay: 0, overtimePay: 0, nightPay: 0, holidayPay: 0, grossPay: 41280,
        incomeTax: 0, localIncomeTax: 0, nationalPension: 0, healthInsurance: 0, longTermCare: 0,
        employmentInsurance: 0, totalDeduction: 0, netPay: 41280 },
      lines: [], warnings: ['BELOW_MINIMUM_WAGE'], excludedItems: [],
    },
    {
      memberId: 8, memberName: '이직원', memberStatus: 'LEFT', deductionType: 'NONE', workMinutes: 120,
      estimatedMinutes: 0, overtimeMinutes: 0, nightMinutes: 0, holidayMinutes: 0, holidayOver8Minutes: 0,
      weeklyHolidayMinutes: 0, estimated: false, amounts: null, lines: [], warnings: ['WAGE_NOT_SET'], excludedItems: [],
    },
  ],
};

describe('사장님 인건비 표', () => {
  const html = markup(<LaborCostTable storeId={1} data={MONTH} />);

  it('총 인건비 = 지급 총액 합, 사업주 부담 보험료 제외, 시급 없는 직원 수', () => {
    // 총 인건비는 Stat(이름 + 굵은 숫자 + 단위)
    expect(html).toMatch(/<dt[^>]*>2026년 12월 총 인건비<\/dt><dd[^>]*>41,280<span[^>]*>원<\/span><\/dd>/);
    expect(textOf(html)).toContain('사업주 부담 보험료는 빠져 있어요.');
    expect(textOf(html)).toContain('시급이 정해지지 않은 직원 1명은 합계에 들어가지 않았어요.');
  });

  it('행: 최저임금 미달 배지, 시급 없으면 "시급을 정해 주세요", 퇴사 표시', () => {
    const rows = [...html.matchAll(/<tr[^>]*data-testid="labor-row"[^>]*>(.*?)<\/tr>/gs)].map((m) => textOf(m[1]));
    expect(rows[0]).toContain('김직원최저임금 미달');
    expect(rows[0]).toContain('41,280원');
    expect(rows[1]).toContain('이직원퇴사');
    expect(rows[1]).toContain('시급을 정해 주세요');
  });

  it('매장 규모를 고르지 않았으면 설정 바로가기, 휴게·주 15시간 안내', () => {
    expect(hrefs(html)).toContain('/stores/1/manage#pay-settings');
    expect(textOf(html)).toContain('휴게는 가산 없는 시간에 쉰 것으로 계산해요.');
    expect(textOf(html)).toContain('4주 평균');
  });
});

describe('마감 화면 급여 경고', () => {
  it('매장 규모 미선택(blocking)은 빨간 안내 + 설정 바로가기, 나머지는 경고 목록', () => {
    const html = markup(<PayrollWarnings storeId={1} warnings={[
      { code: 'WORKFORCE_SIZE_NOT_SET', memberId: null, memberName: null, count: null, blocking: true },
      { code: 'MISSING_CLOCK_OUT_ESTIMATED', memberId: 7, memberName: '김직원', count: 1, blocking: false },
      { code: 'WAGE_NOT_SET', memberId: 8, memberName: '이직원', count: null, blocking: false },
    ]} />);
    expect(textOf(html)).toContain('사업장 규모(5인 이상 여부)를 골라야 급여를 확정하고 마감할 수 있어요.');
    expect(hrefs(html)).toEqual(['/stores/1/manage#pay-settings']);
    expect(textOf(html)).toContain('급여 확인 (마감은 할 수 있어요)');
    expect(textOf(html)).toContain('김직원님: 퇴근 누락 1건은 일정대로 추정해 확정돼요.');
    expect(textOf(html)).toContain('이직원님: 시급이 정해지지 않은 근무가 있어 명세서를 만들지 않아요.');
  });

  it('경고만 있으면 바로가기 없음', () => {
    const html = markup(<PayrollWarnings storeId={1} warnings={[
      { code: 'BELOW_MINIMUM_WAGE', memberId: 7, memberName: '김직원', count: null, blocking: false },
    ]} />);
    expect(hrefs(html)).toEqual([]);
    expect(textOf(html)).toContain('김직원님: 최저임금보다 낮은 시급이 있어요.');
  });
});

describe('시급 이력', () => {
  const wage = (o: Partial<HourlyWage>): HourlyWage => ({
    wageId: 1, memberId: null, hourlyWage: 10320, effectiveFrom: '2026-01-01', createdByName: '박사장',
    createdAt: '2025-12-20T10:00:00', editable: true, minimumWage: 10320, belowMinimumWage: false, ...o,
  });

  it('최저임금 미달 경고, 마감된 기간 행은 자물쇠(지우기 없음), 매장 기본 따름', () => {
    const html = markup(<WageRows onDelete={() => {}} wages={[
      wage({ wageId: 3, effectiveFrom: '2027-01-01', hourlyWage: 10000, minimumWage: 10700, belowMinimumWage: true }),
      wage({ wageId: 2, effectiveFrom: '2026-06-01', hourlyWage: null, memberId: 7 }),
      wage({ wageId: 1, editable: false }),
    ]} />);
    const rows = [...html.matchAll(/<li[^>]*data-testid="wage-row"[^>]*>(.*?)<\/li>/gs)].map((m) => m[1]);
    expect(textOf(rows[0])).toContain('2027년 최저임금 10,700원보다 낮아요');
    expect(rows[0]).toContain('aria-label="시급 지우기"');
    expect(textOf(rows[1])).toContain('매장 기본 따름');
    expect(textOf(rows[2])).toContain('마감됨');
    expect(rows[2]).not.toContain('aria-label="시급 지우기"');
  });
});

describe('급여 메뉴와 퇴사한 매장', () => {
  const store = (role: MyStore['role']): MyStore => ({
    storeId: 1, name: '카페', type: 'STORE', role, status: 'ACTIVE', pendingCount: null, memberCount: null, availableCouponCount: null,
  });

  it('사장님에게는 "급여", 매니저·직원에게는 "내 명세서"', () => {
    expect(textOf(markup(<StoreNav store={store('OWNER')} current="work" />))).toContain('급여');
    // 매니저는 "내 근무·명세서" 묶음 안 "명세서" 탭으로 (설계 D9)
    expect(textOf(markup(<StoreNav store={store('MANAGER')} current="work" />))).toContain('내 근무·명세서');
    expect(textOf(markup(<StoreGroupTabs store={store('MANAGER')} current="work" />))).toContain('명세서');
    expect(textOf(markup(<StoreNav store={store('EMPLOYEE')} current="work" />))).toContain('내 명세서');
    expect(textOf(markup(<StoreNav store={store('EMPLOYEE')} current="work" />))).not.toContain('급여');
  });

  it('퇴사한 매장은 "명세서 보기"만', () => {
    const html = markup(<FormerStores stores={[{ storeId: 5, name: '옛 매장', type: 'STORE', statementCount: 2 }]} />);
    expect(hrefs(html)).toEqual(['/stores/5/payroll']);
    expect(textOf(html)).toContain('확정 명세서 2건');
    expect(textOf(html)).toContain('명세서 보기');
  });
});
