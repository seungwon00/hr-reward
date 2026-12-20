import { describe, expect, it } from 'vitest';
import {
  DEMO_EXCHANGE_ITEM, DEMO_HOURLY_WAGE, DEMO_MEMBER, DEMO_PAYSLIP, DEMO_REWARD, DEMO_RULE, DEMO_SCHEDULE, DEMO_STUDENT,
  DEMO_TEACHER,
} from '@/lib/landingDemo';

// 랜딩 예시 화면 숫자가 기능 규칙과 맞는지 (설계 ui-refresh 7.2)
describe('랜딩 예시 숫자', () => {
  it('근무표 합계·주휴 대상은 법정 휴게를 뺀 실근무로 판정', () => {
    expect(DEMO_SCHEDULE.map((r) => [r.name, r.weeklyLabel, r.eligible])).toEqual([
      ['직원 A', '32시간', true], // 9시간 근무 - 휴게 1시간 = 8시간 × 4일
      ['직원 B', '17시간 30분', true], // 4시간 - 30분 = 3.5시간 × 5일
      ['직원 C', '10시간 30분', false], // 3.5시간 × 3일 (15시간 미만)
    ]);
    expect(DEMO_MEMBER).toMatchObject({ today: '09:00–18:00', breakLabel: '휴게 1시간', weeklyLabel: '32시간', eligible: true });
  });

  it('임금명세서: 기본급 + 주휴수당(주 근무/40 × 8시간), 합계가 맞다', () => {
    expect(DEMO_PAYSLIP).toMatchObject({ baseHours: 128, holidayHours: 25.6 });
    expect(DEMO_PAYSLIP.basePay).toBe(128 * DEMO_HOURLY_WAGE);
    expect(DEMO_PAYSLIP.total).toBe(DEMO_PAYSLIP.basePay + DEMO_PAYSLIP.holidayPay);
  });

  it('보상 규칙(누적 60시간) 대상은 근무표에서 계산', () => {
    expect(DEMO_REWARD.rows.map((r) => [r.name, r.monthlyHours, r.eligible])).toEqual([
      ['직원 A', 128, true], ['직원 B', 70, true], ['직원 C', 42, false],
    ]);
  });

  it('학생 포인트: "3번마다 10점"이면 9번째 출석에 +10점, 잔액 30점, 다음까지 3번, 교환 상품은 잔액으로 바꿀 수 있다', () => {
    expect(DEMO_RULE).toEqual({ name: '간식', every: 3, points: 10 });
    expect(DEMO_STUDENT).toMatchObject({ attendance: 9, earnedNow: 10, balance: 30, remaining: 3 });
    expect(DEMO_STUDENT.ledger.reduce((sum, e) => sum + e.amount, 0)).toBe(DEMO_STUDENT.balance);
    expect(DEMO_EXCHANGE_ITEM.price).toBeLessThanOrEqual(DEMO_STUDENT.balance);
  });

  it('강사 14:00–22:00은 8시간 근무라 법정 휴게 30분, 예상 급여 = 실근무 × 시급', () => {
    expect(DEMO_TEACHER).toMatchObject({ breakLabel: '휴게 30분', hours: 120, expectedPay: 120 * DEMO_HOURLY_WAGE });
  });
});
