import { describe, expect, it } from 'vitest';
import type { Terms } from '@/api/terms';
import {
  isAllChecked,
  requiredTermsChecked,
  toAgreedTerms,
  toggleAllTerms,
  toggleTerms,
} from '@/lib/termsAgreement';

const SERVICE: Terms = { type: 'SERVICE', version: '2026-12-01', title: '서비스 이용약관', required: true, effectiveAt: '2026-12-01T00:00:00' };
const PRIVACY: Terms = { type: 'PRIVACY', version: '2026-12-01', title: '개인정보 수집·이용 동의', required: true, effectiveAt: '2026-12-01T00:00:00' };
const TERMS = [SERVICE, PRIVACY];

describe('약관 체크 상태', () => {
  it('전체 동의를 켜면 모두 체크, 끄면 모두 해제', () => {
    const all = toggleAllTerms(TERMS, true);
    expect([...all]).toEqual(['SERVICE', 'PRIVACY']);
    expect(isAllChecked(TERMS, all)).toBe(true);

    expect(toggleAllTerms(TERMS, false).size).toBe(0);
  });

  it('개별로 모두 체크하면 전체 동의도 체크로 보이고, 하나를 끄면 풀린다', () => {
    let checked = toggleTerms(new Set(), 'SERVICE');
    expect(isAllChecked(TERMS, checked)).toBe(false);

    checked = toggleTerms(checked, 'PRIVACY');
    expect(isAllChecked(TERMS, checked)).toBe(true);

    checked = toggleTerms(checked, 'SERVICE');
    expect(isAllChecked(TERMS, checked)).toBe(false);
    expect([...checked]).toEqual(['PRIVACY']);
  });

  it('토글은 원래 집합을 바꾸지 않는다', () => {
    const before = new Set(['SERVICE'] as const);
    toggleTerms(before, 'PRIVACY');
    expect([...before]).toEqual(['SERVICE']);
  });

  it('필수 약관을 모두 체크해야 가입할 수 있다', () => {
    expect(requiredTermsChecked(TERMS, new Set(['SERVICE']))).toBe(false);
    expect(requiredTermsChecked(TERMS, new Set(['SERVICE', 'PRIVACY']))).toBe(true);
  });

  it('선택 약관은 체크하지 않아도 된다', () => {
    const optional: Terms = { ...PRIVACY, required: false };
    expect(requiredTermsChecked([SERVICE, optional], new Set(['SERVICE']))).toBe(true);
  });

  it('약관을 못 불러왔으면(빈 목록) 가입할 수 없고 전체 동의도 꺼져 있다', () => {
    expect(requiredTermsChecked([], new Set())).toBe(false);
    expect(isAllChecked([], new Set())).toBe(false);
  });

  it('체크한 약관의 type·version만 보낸다', () => {
    expect(toAgreedTerms(TERMS, new Set(['PRIVACY']))).toEqual([{ type: 'PRIVACY', version: '2026-12-01' }]);
    expect(toAgreedTerms(TERMS, toggleAllTerms(TERMS, true))).toEqual([
      { type: 'SERVICE', version: '2026-12-01' },
      { type: 'PRIVACY', version: '2026-12-01' },
    ]);
  });
});
