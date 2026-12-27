import { lazy, type ComponentType } from 'react';

// 라우트별 지연 로드 + 배포 뒤 옛 청크 처리.
// 배포하면 예전 해시의 청크 파일이 지워져, 열어 둔 화면(특히 하루 종일 켜 둔 키오스크)이 다음 화면 청크를 404로 못 받는다.
// 그러면 한 번만 자동 새로고침해 새 index.html·새 청크를 받는다. 무한 새로고침을 막는 표시는 sessionStorage(탭마다)에 남기고,
// 새로고침 뒤에도 실패하면 ChunkErrorBoundary가 "새 버전이 있어요" 안내를 보인다

export const CHUNK_RELOAD_KEY = 'hr-reward.chunkReloaded';

/** 브라우저별 동적 import 실패 문구 (Chrome·Edge / Safari / Firefox) + webpack식 ChunkLoadError */
const CHUNK_ERROR = /Failed to fetch dynamically imported module|Importing a module script failed|error loading dynamically imported module|Loading chunk .* failed/i;

export function isChunkLoadError(error: unknown): boolean {
  if (!(error instanceof Error)) return false;
  return error.name === 'ChunkLoadError' || CHUNK_ERROR.test(error.message);
}

interface Env {
  storage: Pick<Storage, 'getItem' | 'setItem' | 'removeItem'> | null;
  reload: () => void;
}

const browserEnv = (): Env => {
  let storage: Env['storage'] = null;
  try {
    storage = window.sessionStorage;
  } catch {
    // 저장소를 못 쓰면(사생활 보호 모드 등) 자동 새로고침 없이 바로 안내
  }
  return { storage, reload: () => window.location.reload() };
};

/**
 * 동적 import 결과 처리. 성공하면 표시를 지우고, 청크 실패면 표시가 없을 때만 표시를 남기고 새로고침(끝나지 않는 Promise),
 * 표시가 있으면(이미 한 번 새로고침함) 오류를 그대로 던져 안내 화면으로. 청크 실패가 아닌 오류는 그대로 던진다
 */
export function loadWithReload<T>(load: () => Promise<T>, env: Env = browserEnv()): Promise<T> {
  return load().then(
    (module) => {
      env.storage?.removeItem(CHUNK_RELOAD_KEY);
      return module;
    },
    (error: unknown) => {
      if (!isChunkLoadError(error) || !env.storage || env.storage.getItem(CHUNK_RELOAD_KEY)) throw error;
      env.storage.setItem(CHUNK_RELOAD_KEY, '1');
      env.reload();
      return new Promise<T>(() => {});
    },
  );
}

/** React.lazy + 옛 청크 처리 */
// eslint-disable-next-line @typescript-eslint/no-explicit-any -- React.lazy와 같은 제약 (어떤 props의 페이지든)
export const lazyPage = <T extends ComponentType<any>>(load: () => Promise<{ default: T }>) =>
  lazy(() => loadWithReload(load));

/** 안내 화면의 새로고침 버튼: 표시를 지우고 새로고침 (다시 한 번 자동 새로고침 기회가 생긴다) */
export function reloadForNewVersion(env: Env = browserEnv()) {
  env.storage?.removeItem(CHUNK_RELOAD_KEY);
  env.reload();
}
