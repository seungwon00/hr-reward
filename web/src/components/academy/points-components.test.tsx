import { describe, expect, it } from 'vitest';
import { ClosingSummaryTable } from '@/components/academy/student-closing-panel';
import { RewardRulesPanel } from '@/components/academy/reward-rules-panel';
import { labelFor, markup, textOf } from '@/test/markup';

describe('학생 월 마감 요약', () => {
  it('학생별 수업·출석·지각·결석과 개근 표시', () => {
    const text = textOf(markup(<ClosingSummaryTable closing={{
      closingId: 1, month: '2027-03', closedAt: '2027-04-01T09:00:00', closedByName: '원장', cancelledAt: null,
      cancelledByName: null,
      summaries: [{ studentId: 1, name: '김민준', sessionCount: 8, attendedCount: 8, lateCount: 1, earlyLeaveCount: 0,
        absentCount: 0, excusedCount: 0, missingCheckOutCount: 0, attendanceDays: 8, perfect: true }],
    }} />));
    expect(text).toContain('2027년 3월 요약');
    expect(text).toContain('김민준88100');
    expect(text).toContain('🏅');
  });
});

describe('보상 규칙 화면', () => {
  it('입력칸마다 라벨이 붙어 있다', () => {
    const html = markup(<RewardRulesPanel storeId={1} />);
    expect(labelFor(html, 'rule-name')).toBe('이름 (태블릿에 보여요)');
    expect(labelFor(html, 'rule-threshold')).toBe('몇 번마다');
    expect(labelFor(html, 'rule-points')).toBe('포인트');
  });
});
