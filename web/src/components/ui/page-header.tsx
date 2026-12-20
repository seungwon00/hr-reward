import type { ReactNode } from 'react';

/**
 * 페이지 헤더 (설계 ui-refresh 3.1): 작은 머리말(매장 이름) + 화면 이름 + 한 줄 설명 + 주요 버튼 1개.
 * 메뉴는 헤더에 넣지 않는다 (AppShell nav 자리)
 */
export function PageHeader({ eyebrow, title, description, action }: {
  eyebrow?: ReactNode;
  title: ReactNode;
  description?: ReactNode;
  /** 주요 버튼 하나. 나머지 동작은 각 섹션 안에 둔다 */
  action?: ReactNode;
}) {
  return (
    <div className="flex flex-wrap items-end justify-between gap-4 print:hidden">
      <div className="flex min-w-0 flex-col gap-1">
        {eyebrow && <p className="text-sm text-muted-foreground">{eyebrow}</p>}
        <h1 className="text-2xl font-semibold tracking-tight md:text-3xl">{title}</h1>
        {description && <p className="text-sm text-muted-foreground md:text-base">{description}</p>}
      </div>
      {action && <div className="shrink-0">{action}</div>}
    </div>
  );
}
