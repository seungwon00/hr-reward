// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest';
import { MenuNotice } from '@/components/ui/menu-notice';
import { cleanup, click, render } from '@/test/dom';

const KEY = 'hr-reward.menu-notice.v1';
const notice = () => document.querySelector('[data-testid="menu-notice"]');

afterEach(() => {
  cleanup();
  localStorage.clear();
  vi.restoreAllMocks();
});

describe('"메뉴가 바뀌었어요" 첫 안내 (jsdom)', () => {
  it('처음에는 보이고, 닫으면 기억해서 다시 안 보인다', async () => {
    await render(<MenuNotice />);
    expect(notice()!.textContent).toContain('메뉴가 바뀌었어요');

    await click(notice()!.querySelector('button')!);
    expect(notice()).toBeNull();
    expect(localStorage.getItem(KEY)).toBe('seen');

    await render(<MenuNotice />);
    expect(notice()).toBeNull();
  });

  it('닫기 버튼에 이름이 있다', async () => {
    await render(<MenuNotice />);
    expect(notice()!.querySelector('button')!.getAttribute('aria-label')).toBe('메뉴 안내 닫기');
  });

  it('저장소를 못 쓰면 오류 없이 띄우지 않는다', async () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('SecurityError');
    });
    await render(<MenuNotice />);
    expect(notice()).toBeNull();
  });

  it('저장에 실패해도 닫힌다', async () => {
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('QuotaExceededError');
    });
    await render(<MenuNotice />);
    await click(notice()!.querySelector('button')!);
    expect(notice()).toBeNull();
  });
});
