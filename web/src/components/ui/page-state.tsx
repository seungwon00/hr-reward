import type { ReactNode } from 'react';
import { RotateCw } from 'lucide-react';
import type { ErrorView } from '@/api/errorMessage';
import { AppShell } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { PageHeader } from '@/components/ui/page-header';
import { Skeleton } from '@/components/ui/skeleton';

/**
 * 화면 전체 오류 (설계 ui-refresh 3.8): 페이지 헤더 바로 아래 빨간 상자 + 다시 시도 버튼.
 * 섹션 안 오류는 FormError(폼 맨 위)를 쓴다
 */
export function PageError({ error, onRetry }: { error: ErrorView; onRetry?: () => void }) {
  return (
    <div role="alert" data-testid="page-error"
      className="flex flex-wrap items-start justify-between gap-3 rounded-2xl border border-destructive/30 bg-destructive/5 px-4 py-3 text-sm text-destructive">
      <div className="flex flex-col gap-1">
        <p className="font-medium">{error.message}</p>
        {error.details.length > 0 && (
          <ul className="list-disc pl-5">{error.details.map((d) => <li key={d}>{d}</li>)}</ul>
        )}
      </div>
      {onRetry && (
        <button type="button" onClick={onRetry} className={`${buttonStyles.secondary} flex items-center gap-1.5`}>
          <RotateCw className="h-4 w-4" aria-hidden="true" /> 다시 시도
        </button>
      )}
    </div>
  );
}

/** 페이지를 불러오는 중: 헤더 자리 + 섹션 자리 스켈레톤. 화면 읽기 프로그램에는 "불러오는 중" */
export function PageLoading({ children }: { children?: ReactNode }) {
  return (
    <div aria-busy="true" className="flex flex-col gap-6" data-testid="page-loading">
      <span className="sr-only">불러오는 중</span>
      <div className="flex flex-col gap-2">
        <Skeleton className="h-4 w-24" />
        <Skeleton className="h-8 w-40" />
        <Skeleton className="h-4 w-64 max-w-full" />
      </div>
      {children ?? <Skeleton className="h-40 w-full" />}
    </div>
  );
}

/** 매장·학원 하위 화면을 불러오는 중 (내 역할 확인 전) */
export function ShellLoading({ wide = false }: { wide?: boolean }) {
  return <AppShell wide={wide} header={<PageLoading />}>{null}</AppShell>;
}

/** 매장·학원 하위 화면을 불러오지 못함: 화면 이름 + 헤더 아래 오류 + 다시 시도 */
export function ShellError({ title, error, onRetry, wide = false }: {
  title: string;
  error: ErrorView;
  onRetry?: () => void;
  wide?: boolean;
}) {
  return (
    <AppShell wide={wide} header={<PageHeader title={title} />}>
      <PageError error={error} onRetry={onRetry} />
    </AppShell>
  );
}
