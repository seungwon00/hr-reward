import { describe, expect, it } from 'vitest';
import type { CouponTemplate } from '@/api/coupon';
import type { RewardRule } from '@/api/reward';
import { RuleForm } from '@/components/coupon/reward-rule-panel';
import { inputTag, markup, textOf } from '@/test/markup';

const TEMPLATES: CouponTemplate[] = [
  { templateId: 3, name: '음료 1잔 무료', description: null, iconKey: null, validDays: 30, active: true, createdAt: '2030-01-01T00:00:00' },
];

const coverRule: RewardRule = {
  ruleId: 9, type: 'SHIFT_COVER', name: '대타 보상', minScheduleCount: null, minWorkHours: null, minCoverCount: 3,
  couponTemplateId: 3, couponName: '음료 1잔 무료', quantity: 1, active: true, couponActive: true,
};

const noop = async () => {};

describe('보상 규칙 폼: 대타 N회', () => {
  it('새 규칙의 유형에 "대타 N회"가 있다', () => {
    const html = markup(<RuleForm storeId={1} rule={null} templates={TEMPLATES} onClose={() => {}} onSaved={noop} />);

    expect([...html.matchAll(/role="radio"[^>]*>(.*?)<\/button>/g)].map((m) => textOf(m[1])))
      .toEqual(['개근', '누적 근무', '대타 N회']);
  });

  it('대타 규칙은 횟수 입력(1~31)과 설명을 보여 준다', () => {
    const html = markup(<RuleForm storeId={1} rule={coverRule} templates={TEMPLATES} onClose={() => {}} onSaved={noop} />);
    const text = textOf(html);

    expect(text).toContain('유형: 대타 N회');
    expect(text).toContain('조건: 이번 달 대타');
    expect(text).toContain('받은 대타 근무를 퇴근까지 마친 횟수');
    expect(inputTag(html, 'rule-min-cover-count')).toContain('value="3"');
    expect(inputTag(html, 'rule-min-schedule-count')).toBeNull();
    expect(inputTag(html, 'rule-min-work-hours')).toBeNull();
  });
});
