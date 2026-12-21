import type { ReactNode } from 'react';

const TONE = {
  default: 'text-foreground',
  accent: 'text-accent-strong',
} as const;

/**
 * 숫자 강조 (설계 ui-refresh 3.4): 굵은 숫자(tabular-nums) + 작은 단위 + 이름.
 * 색만으로 뜻을 전하지 않는다: 이름(label)이 항상 함께 보인다
 */
export function Stat({ label, value, unit, tone = 'default' }: {
  label: ReactNode;
  value: number | string;
  unit?: string;
  tone?: keyof typeof TONE;
}) {
  return (
    <div className="flex flex-col gap-1 rounded-2xl bg-foreground/[0.03] px-4 py-3" data-testid="stat">
      <dt className="text-xs text-muted-foreground">{label}</dt>
      <dd className={`text-3xl font-bold tabular-nums ${TONE[tone]}`}>
        {typeof value === 'number' ? value.toLocaleString() : value}
        {unit && <span className="ml-0.5 text-sm font-medium text-muted-foreground">{unit}</span>}
      </dd>
    </div>
  );
}

/** Stat 여러 개를 한 줄에 (2~4개). columns: 넓은 화면의 칸 수 */
export function StatRow({ label, columns = 4, children }: { label: string; columns?: 2 | 4; children: ReactNode }) {
  return <dl aria-label={label} className={`grid grid-cols-2 gap-2 ${columns === 4 ? 'sm:grid-cols-4' : ''}`}>{children}</dl>;
}
