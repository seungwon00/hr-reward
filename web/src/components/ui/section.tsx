import type { ReactNode } from 'react';

/**
 * 섹션 카드 (설계 ui-refresh 3.2): 제목 + 선택 설명 + 오른쪽 보조 동작 + 본문.
 * 기존 Panel을 화면별 PR(3c·3d)에서 차례로 바꾼다
 */
export function Section({ title, description, action, id, children }: {
  title: ReactNode;
  description?: ReactNode;
  action?: ReactNode;
  id?: string;
  children: ReactNode;
}) {
  return (
    <section id={id} className="flex flex-col gap-4 rounded-2xl border border-border bg-card p-5 md:p-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex min-w-0 flex-col gap-1">
          <h2 className="text-lg font-semibold">{title}</h2>
          {description && <p className="text-sm text-muted-foreground">{description}</p>}
        </div>
        {action}
      </div>
      {children}
    </section>
  );
}
