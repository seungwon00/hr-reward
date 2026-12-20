import type { ComponentType, ReactNode } from 'react';
import type { IllustrationProps } from '@/components/illustrations/illustration';

/**
 * 빈 화면 (설계 ui-refresh 3.6): 작은 일러스트(장식, aria-hidden) + 제목 + 설명 + 다음 행동.
 * 다음 행동은 권한이 있을 때만 넘긴다 (없으면 설명에 누구에게 요청할지 쓴다)
 */
export function EmptyState({ illustration: Art, title, description, action }: {
  illustration?: ComponentType<IllustrationProps>;
  title: ReactNode;
  description?: ReactNode;
  action?: ReactNode;
}) {
  return (
    <div className="flex flex-col items-center gap-3 px-4 py-8 text-center" data-testid="empty-state">
      {Art && <Art className="h-24 w-auto text-foreground/60" />}
      <p className="text-base font-semibold">{title}</p>
      {description && <p className="max-w-md text-sm text-muted-foreground">{description}</p>}
      {action && <div className="mt-1 flex flex-wrap justify-center gap-2">{action}</div>}
    </div>
  );
}
