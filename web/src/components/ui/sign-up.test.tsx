import { describe, expect, it } from 'vitest';
import type { Terms } from '@/api/terms';
import { TermsSection } from '@/components/ui/sign-up';
import { inputTag, labelFor, markup } from '@/test/markup';

const TERMS: Terms[] = [
  { type: 'SERVICE', version: '2026-12-01', title: '서비스 이용약관', required: true, effectiveAt: '2026-12-01T00:00:00' },
  { type: 'PRIVACY', version: '2026-12-01', title: '개인정보 수집·이용 동의', required: true, effectiveAt: '2026-12-01T00:00:00' },
];

const noop = () => {};
const render = (checked: ReadonlySet<'SERVICE' | 'PRIVACY'> = new Set()) =>
  markup(<TermsSection terms={TERMS} checked={checked} onToggle={noop} onToggleAll={noop} />);

describe('가입 약관 체크박스 접근성', () => {
  it('체크박스마다 id가 있고 label이 연결돼 이름이 읽힌다 ("on"이 아니라)', () => {
    const html = render();

    expect(labelFor(html, 'terms-all')).toBe('전체 동의');
    expect(labelFor(html, 'terms-SERVICE')).toBe('(필수) 서비스 이용약관');
    expect(labelFor(html, 'terms-PRIVACY')).toBe('(필수) 개인정보 수집·이용 동의');
    for (const id of ['terms-all', 'terms-SERVICE', 'terms-PRIVACY']) {
      expect(inputTag(html, id)).toContain('type="checkbox"');
    }
  });

  it('체크 상태가 반영된다 (전체 동의는 모두 체크일 때만)', () => {
    const partial = render(new Set(['SERVICE']));
    expect(inputTag(partial, 'terms-SERVICE')).toContain('checked');
    expect(inputTag(partial, 'terms-PRIVACY')).not.toContain('checked');
    expect(inputTag(partial, 'terms-all')).not.toContain('checked');

    expect(inputTag(render(new Set(['SERVICE', 'PRIVACY'])), 'terms-all')).toContain('checked');
  });

  it('보기 링크는 새 탭으로 열고 어떤 약관인지 읽힌다', () => {
    const html = render();

    expect(html).toContain('href="/terms" target="_blank" rel="noopener noreferrer" aria-label="서비스 이용약관 보기 (새 탭)"');
    expect(html).toContain('href="/privacy"');
  });
});
