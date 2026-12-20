/** 자리 맞춤 회색 블록 (설계 ui-refresh 3.7). 동작 줄이기 설정이면 깜빡이지 않는다 */
export function Skeleton({ className = 'h-4 w-full' }: { className?: string }) {
  return <div aria-hidden="true" className={`animate-pulse rounded-xl bg-foreground/10 motion-reduce:animate-none ${className}`} />;
}

/** 불러오는 중인 영역: 화면 읽기 프로그램에는 "불러오는 중"을 알린다 */
export function LoadingBlock({ lines = 3, className = '' }: { lines?: number; className?: string }) {
  return (
    <div aria-busy="true" className={`flex flex-col gap-3 ${className}`} data-testid="loading">
      <span className="sr-only">불러오는 중</span>
      {Array.from({ length: lines }, (_, i) => <Skeleton key={i} className={i === 0 ? 'h-6 w-1/3' : 'h-4 w-full'} />)}
    </div>
  );
}
