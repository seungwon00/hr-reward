import { VIEW_SIZES, type ViewSize } from '@/lib/viewSize';

/** [작게 · 보통 · 크게]. 모바일(sm 미만)에서는 숨기고 기본 크기로 보인다 */
export function ViewSizeToggle({ value, onChange, label }: {
  value: ViewSize;
  onChange: (size: ViewSize) => void;
  /** 스크린리더용 이름. 예: "근무표 보기 크기" */
  label: string;
}) {
  return (
    <div role="group" aria-label={label} className="hidden gap-0.5 rounded-xl bg-foreground/5 p-0.5 sm:flex">
      {VIEW_SIZES.map(({ key, label: text }) => (
        <button key={key} type="button" aria-pressed={value === key} onClick={() => onChange(key)}
          className={`rounded-lg px-2.5 py-1 text-xs font-medium transition-colors ${
            value === key ? 'bg-background shadow-sm' : 'text-muted-foreground hover:text-foreground'
          }`}>
          {text}
        </button>
      ))}
    </div>
  );
}
