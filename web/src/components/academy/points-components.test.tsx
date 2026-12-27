import { describe, expect, it } from 'vitest';
import type { LedgerEntry } from '@/api/studentPoints';
import { ExchangeItemsPanel } from '@/components/academy/exchange-items-panel';
import { ClosingSummaryTable } from '@/components/academy/student-closing-panel';
import { PointLedgerList } from '@/components/academy/student-points-panel';
import { RewardRulesPanel } from '@/components/academy/reward-rules-panel';
import { hrefs, labelFor, markup, textOf } from '@/test/markup';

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

  it('수업한 학생이 없으면 안내', () => {
    const text = textOf(markup(<ClosingSummaryTable closing={{
      closingId: 2, month: '2027-08', closedAt: '2027-09-01T09:00:00', closedByName: '원장', cancelledAt: null,
      cancelledByName: null, summaries: [],
    }} />));
    expect(text).toContain('2027년 8월 요약');
    expect(text).toContain('이 달에 수업한 학생이 없어요');
  });
});

describe('포인트 내역', () => {
  const entry = (over: Partial<LedgerEntry>): LedgerEntry => ({
    entryId: 1, amount: -100, type: 'SPEND_EXCHANGE', memo: '과자 1봉', periodKey: null, refType: 'EXCHANGE_ITEM', refId: 3,
    reversed: false, cancelReason: null, createdAt: '2027-03-02T15:00:00', ...over,
  });

  it('교환 취소(환불) 줄에 취소 사유를 붙인다', () => {
    const html = markup(<PointLedgerList ledger={[
      entry({ entryId: 2, amount: 100, type: 'REVERSAL', memo: '과자 1봉 교환 취소 (환불)', refType: 'LEDGER', refId: 1, cancelReason: '잘못 교환' }),
      entry({ reversed: true }),
    ]} />);
    expect(textOf(html)).toContain('과자 1봉 교환 취소 (환불) · 사유: 잘못 교환');
    expect(textOf(html).match(/사유:/g)).toHaveLength(1);
  });

  it('사유 없이 취소하면 사유를 붙이지 않는다', () => {
    const html = markup(<PointLedgerList ledger={[entry({ type: 'REVERSAL', amount: 100, memo: '과자 1봉 교환 취소 (환불)' })]} />);
    expect(textOf(html)).not.toContain('사유');
  });
});

describe('교환 상품 안내', () => {
  it('"쿠폰 종류" 단계는 보이지 않고, 교환 쿠폰 사용 처리는 포인트·쿠폰의 쿠폰 사용 처리 탭으로 안내', () => {
    const html = markup(<ExchangeItemsPanel storeId={1} />);
    expect(textOf(html)).toContain('쿠폰 사용 처리로 코드를 입력해 써요');
    expect(textOf(html)).not.toContain('쿠폰 종류');
    expect(hrefs(html)).toEqual(['/stores/1/points?tab=coupons']);
  });

  it('한 폼: 이름·필요 포인트·사용 기한 입력칸에 라벨', () => {
    const html = markup(<ExchangeItemsPanel storeId={1} />);
    expect(labelFor(html, 'exchange-name')).toBe('상품 이름');
    expect(labelFor(html, 'exchange-price')).toBe('필요 포인트');
    expect(labelFor(html, 'exchange-valid-days')).toBe('사용 기한 (일)');
  });
});

describe('포인트 규칙 화면', () => {
  it('제목은 "포인트 규칙", 입력칸마다 라벨, 이름은 선택', () => {
    const html = markup(<RewardRulesPanel storeId={1} />);
    expect(textOf(html)).toContain('포인트 규칙');
    expect(textOf(html)).not.toContain('보상 규칙');
    expect(labelFor(html, 'rule-name')).toBe('이름 (선택, 비우면 내용 그대로)');
    expect(labelFor(html, 'rule-threshold')).toBe('몇 번마다');
    expect(labelFor(html, 'rule-points')).toBe('주는 포인트');
    expect(html).not.toMatch(/id="rule-name"[^>]*required/);
    expect(html).toContain('placeholder="출석 10번마다 +100점"');
  });
});
