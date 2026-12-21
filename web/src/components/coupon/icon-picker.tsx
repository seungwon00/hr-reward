import { useId, useRef } from 'react';
import { COUPON_ICONS, defaultIconLabel, iconFor, isKnownIconKey, type IconKind } from '@/lib/couponIcons';

/**
 * 아이콘 고르기 격자 (설계 ui-refresh 6.3): 라디오 그룹. 첫 칸은 "기본 아이콘", 그다음 26개.
 * 키보드: Tab으로 들어오면 고른 칸에 포커스, 방향키(←↑ 이전, →↓ 다음)·Home·End로 옮기며 고른다, Space·Enter도 고른다.
 * 칸마다 aria-label = 화면 이름. 모르는 키(value)는 기본 아이콘이 고른 칸으로 보이지만, 건드리지 않으면 value는 그대로다
 */
export function IconPicker({ label, value, onChange, kind = 'coupon', disabled = false }: {
  /** 그룹 이름 ("아이콘") */
  label: string;
  value: string | null;
  onChange: (key: string | null) => void;
  kind?: IconKind;
  disabled?: boolean;
}) {
  const options: { key: string | null; label: string }[] = [
    { key: null, label: defaultIconLabel(kind) },
    ...COUPON_ICONS.map((d) => ({ key: d.key, label: d.label })),
  ];
  const checked = isKnownIconKey(value) ? value : null;
  const checkedIndex = options.findIndex((o) => o.key === checked);
  const refs = useRef<(HTMLButtonElement | null)[]>([]);

  const select = (index: number) => {
    onChange(options[index].key);
    refs.current[index]?.focus();
  };

  const onKeyDown = (event: React.KeyboardEvent, index: number) => {
    const last = options.length - 1;
    const next: Record<string, number> = {
      ArrowRight: index === last ? 0 : index + 1,
      ArrowDown: index === last ? 0 : index + 1,
      ArrowLeft: index === 0 ? last : index - 1,
      ArrowUp: index === 0 ? last : index - 1,
      Home: 0,
      End: last,
    };
    if (!(event.key in next)) return;
    event.preventDefault();
    select(next[event.key]);
  };

  const id = useId();
  return (
    <div className="flex flex-col gap-2">
      <span id={id} className="text-sm font-medium text-muted-foreground">
        {label} <span className="font-normal">· {options[checkedIndex].label}</span>
      </span>
      <div role="radiogroup" aria-labelledby={id} data-testid="icon-picker"
        className="grid grid-cols-6 gap-1.5 sm:grid-cols-9">
        {options.map((o, i) => {
          const { Icon, chip } = iconFor(o.key, kind);
          const on = i === checkedIndex;
          return (
            <button key={o.key ?? 'default'} type="button" role="radio" aria-checked={on} aria-label={o.label}
              title={o.label} tabIndex={on ? 0 : -1} disabled={disabled}
              ref={(el) => { refs.current[i] = el; }}
              onClick={() => select(i)} onKeyDown={(e) => onKeyDown(e, i)}
              className={`flex aspect-square items-center justify-center rounded-xl border transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent-strong disabled:opacity-50 ${
                on ? 'border-accent-strong ring-1 ring-accent-strong' : 'border-border hover:border-foreground/30'}`}>
              <span aria-hidden="true" className={`flex h-8 w-8 items-center justify-center rounded-full ${chip}`}>
                <Icon className="h-4 w-4" strokeWidth={1.75} />
              </span>
            </button>
          );
        })}
      </div>
    </div>
  );
}
