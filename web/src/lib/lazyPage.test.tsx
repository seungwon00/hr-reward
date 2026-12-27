// @vitest-environment jsdom
import { Component, type ReactNode, Suspense } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ChunkErrorBoundary, NewVersionNotice } from '@/components/ui/route-fallback';
import { CHUNK_RELOAD_KEY, isChunkLoadError, loadWithReload, reloadForNewVersion } from '@/lib/lazyPage';
import { button, cleanup, click, render, textOf, waitFor } from '@/test/dom';

// 배포 뒤 옛 청크: 한 번만 자동 새로고침, 그래도 실패하면 "새 버전이 있어요" 안내 (무한 새로고침 방지 표시는 sessionStorage)

const chunkError = () => new TypeError('Failed to fetch dynamically imported module: https://x/assets/WorkPage-abc.js');

function memoryStorage(initial: Record<string, string> = {}) {
  const data = new Map(Object.entries(initial));
  return {
    data,
    getItem: (k: string) => data.get(k) ?? null,
    setItem: (k: string, v: string) => void data.set(k, v),
    removeItem: (k: string) => void data.delete(k),
  };
}

afterEach(() => {
  cleanup();
  sessionStorage.clear();
});

describe('청크 로드 실패 구분', () => {
  it('브라우저별 동적 import 실패 문구와 ChunkLoadError만', () => {
    expect(isChunkLoadError(chunkError())).toBe(true);
    expect(isChunkLoadError(new TypeError('Importing a module script failed.'))).toBe(true);
    expect(isChunkLoadError(new TypeError('error loading dynamically imported module: x'))).toBe(true);
    expect(isChunkLoadError(Object.assign(new Error('Loading chunk 3 failed'), { name: 'ChunkLoadError' }))).toBe(true);
    expect(isChunkLoadError(new Error('Cannot read properties of undefined'))).toBe(false);
    expect(isChunkLoadError('Failed to fetch dynamically imported module')).toBe(false);
  });
});

describe('옛 청크 자동 새로고침', () => {
  it('처음 실패하면 표시를 남기고 한 번 새로고침 (Promise는 끝나지 않는다)', async () => {
    const storage = memoryStorage();
    const reload = vi.fn();
    let settled = false;
    void loadWithReload(() => Promise.reject(chunkError()), { storage, reload }).finally(() => { settled = true; });
    await new Promise((r) => setTimeout(r, 10));

    expect(reload).toHaveBeenCalledTimes(1);
    expect(storage.data.get(CHUNK_RELOAD_KEY)).toBe('1');
    expect(settled).toBe(false);
  });

  it('새로고침한 뒤에도 실패하면 새로고침하지 않고 오류를 던진다 (안내 화면으로)', async () => {
    const storage = memoryStorage({ [CHUNK_RELOAD_KEY]: '1' });
    const reload = vi.fn();
    await expect(loadWithReload(() => Promise.reject(chunkError()), { storage, reload })).rejects.toThrow('dynamically imported');
    expect(reload).not.toHaveBeenCalled();
  });

  it('청크 실패가 아닌 오류는 새로고침 없이 그대로 던진다', async () => {
    const storage = memoryStorage();
    const reload = vi.fn();
    await expect(loadWithReload(() => Promise.reject(new Error('boom')), { storage, reload })).rejects.toThrow('boom');
    expect(reload).not.toHaveBeenCalled();
    expect(storage.data.size).toBe(0);
  });

  it('불러오기에 성공하면 표시를 지운다 (다음 배포 때 다시 한 번 자동 새로고침)', async () => {
    const storage = memoryStorage({ [CHUNK_RELOAD_KEY]: '1' });
    const module = { default: () => null };
    await expect(loadWithReload(() => Promise.resolve(module), { storage, reload: vi.fn() })).resolves.toBe(module);
    expect(storage.data.has(CHUNK_RELOAD_KEY)).toBe(false);
  });

  it('저장소를 못 쓰면 무한 새로고침 대신 바로 안내로', async () => {
    const reload = vi.fn();
    await expect(loadWithReload(() => Promise.reject(chunkError()), { storage: null, reload })).rejects.toThrow();
    expect(reload).not.toHaveBeenCalled();
  });

  it('안내의 새로고침 버튼은 표시를 지우고 새로고침', () => {
    const storage = memoryStorage({ [CHUNK_RELOAD_KEY]: '1' });
    const reload = vi.fn();
    reloadForNewVersion({ storage, reload });
    expect(storage.data.has(CHUNK_RELOAD_KEY)).toBe(false);
    expect(reload).toHaveBeenCalledTimes(1);
  });
});

class Outer extends Component<{ children: ReactNode }, { error: Error | null }> {
  state: { error: Error | null } = { error: null };
  static getDerivedStateFromError(error: Error) {
    return { error };
  }
  render() {
    return this.state.error ? <p data-testid="outer">바깥: {this.state.error.message}</p> : this.props.children;
  }
}

describe('라우트 오류 경계', () => {
  function Throws({ error }: { error: Error }): never {
    throw error;
  }

  it('청크 실패면 "새 버전이 있어요" + 새로고침 버튼', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {});
    await render(<ChunkErrorBoundary><Suspense fallback={null}><Throws error={chunkError()} /></Suspense></ChunkErrorBoundary>);
    const notice = await waitFor(() => document.querySelector<HTMLElement>('[data-testid="new-version"]'));
    expect(notice.getAttribute('role')).toBe('alert');
    expect(textOf(notice)).toContain('새 버전이 있어요. 새로고침해 주세요');
    expect(button('새로고침', notice)).not.toBeNull();
    vi.restoreAllMocks();
  });

  it('다른 오류는 잡지 않고 바깥 경계로 넘긴다', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {});
    await render(<Outer><ChunkErrorBoundary><Throws error={new Error('boom')} /></ChunkErrorBoundary></Outer>);
    expect(textOf(await waitFor(() => document.querySelector('[data-testid="outer"]')))).toBe('바깥: boom');
    expect(document.querySelector('[data-testid="new-version"]')).toBeNull();
    vi.restoreAllMocks();
  });

  it('안내 버튼을 누르면 onReload', async () => {
    const onReload = vi.fn();
    await render(<NewVersionNotice onReload={onReload} />);
    await click(button('새로고침')!);
    expect(onReload).toHaveBeenCalledTimes(1);
  });
});
