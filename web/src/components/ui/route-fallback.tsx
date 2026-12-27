import { Component, type ReactNode } from 'react';
import { RotateCw } from 'lucide-react';
import { buttonStyles } from '@/components/ui/button-styles';
import { Skeleton } from '@/components/ui/skeleton';
import { isChunkLoadError, reloadForNewVersion } from '@/lib/lazyPage';

// 라우트 지연 로드 동안·실패 때 보이는 화면. AppShell 등을 끌어오지 않게 가볍게 둔다 (첫 화면·키오스크 청크를 작게)

/** 화면 코드를 받는 중: 머리 자리 + 본문 자리 스켈레톤 */
export function RouteFallback() {
  return (
    <div aria-busy="true" className="mx-auto flex w-full max-w-5xl flex-col gap-6 px-4 py-8" data-testid="route-loading">
      <span className="sr-only">불러오는 중</span>
      <div className="flex flex-col gap-2">
        <Skeleton className="h-4 w-24" />
        <Skeleton className="h-8 w-40" />
      </div>
      <Skeleton className="h-40 w-full" />
    </div>
  );
}

/** 새로고침해도 화면 코드를 못 받았을 때 (배포 직후 옛 청크 등) */
export function NewVersionNotice({ onReload = () => reloadForNewVersion() }: { onReload?: () => void }) {
  return (
    <div role="alert" data-testid="new-version"
      className="mx-auto flex min-h-[60vh] max-w-md flex-col items-center justify-center gap-4 px-4 text-center">
      <p className="text-lg font-semibold">새 버전이 있어요. 새로고침해 주세요</p>
      <p className="text-sm text-muted-foreground">화면을 새로 받아야 계속 쓸 수 있어요.</p>
      <button type="button" onClick={onReload} className={`${buttonStyles.primary} flex items-center gap-1.5`}>
        <RotateCw className="h-4 w-4" aria-hidden="true" /> 새로고침
      </button>
    </div>
  );
}

/** 청크 로드 실패만 잡아 안내를 보인다. 다른 오류는 render에서 다시 던져 위쪽으로 넘긴다 */
export class ChunkErrorBoundary extends Component<{ children: ReactNode }, { error: unknown }> {
  state: { error: unknown } = { error: null };

  static getDerivedStateFromError(error: unknown) {
    return { error };
  }

  render() {
    if (this.state.error === null) return this.props.children;
    if (isChunkLoadError(this.state.error)) return <NewVersionNotice />;
    throw this.state.error;
  }
}
