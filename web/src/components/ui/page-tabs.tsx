import { useId, useRef, type ReactNode } from 'react';
import type { PageTab } from '@/lib/usePageTab';

/**
 * 페이지 안 탭 줄 (설계 ui-refresh 2.1). role="tablist", 좌우 방향키·Home·End로 옮긴다. 고른 탭 상태는 usePageTab(?tab=)
 */
export function PageTabs<K extends string>({ label, tabs, current, onSelect, children }: {
  label: string;
  tabs: readonly PageTab<K>[];
  current: K;
  onSelect: (key: K) => void;
  /** 고른 탭의 내용 */
  children: ReactNode;
}) {
  const id = useId();
  const refs = useRef<(HTMLButtonElement | null)[]>([]);
  const index = tabs.findIndex((t) => t.key === current);

  const move = (event: React.KeyboardEvent, i: number) => {
    const last = tabs.length - 1;
    const next = ({ ArrowRight: i === last ? 0 : i + 1, ArrowLeft: i === 0 ? last : i - 1, Home: 0, End: last } as Record<string, number>)[event.key];
    if (next === undefined) return;
    event.preventDefault();
    onSelect(tabs[next].key);
    refs.current[next]?.focus();
  };

  return (
    <div className="flex flex-col gap-6">
      <div role="tablist" aria-label={label} className="flex gap-4 overflow-x-auto border-b border-border text-sm print:hidden">
        {tabs.map((t, i) => (
          <button key={t.key} type="button" role="tab" id={`${id}-${t.key}`} aria-selected={i === index}
            aria-controls={`${id}-panel`} tabIndex={i === index ? 0 : -1} data-tab={t.key}
            ref={(el) => { refs.current[i] = el; }}
            onClick={() => onSelect(t.key)} onKeyDown={(e) => move(e, i)}
            className={`shrink-0 border-b-2 px-1 pb-2 font-medium ${i === index
              ? 'border-accent-strong text-foreground' : 'border-transparent text-muted-foreground hover:text-foreground'}`}>
            {t.label}
            {t.badge}
          </button>
        ))}
      </div>
      <div role="tabpanel" id={`${id}-panel`} aria-labelledby={`${id}-${current}`} className="flex flex-col gap-6">
        {children}
      </div>
    </div>
  );
}
