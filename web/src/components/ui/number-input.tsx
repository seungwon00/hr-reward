import type { NumberField } from '@/lib/numberField';

type InputProps = Omit<React.InputHTMLAttributes<HTMLInputElement>, 'type' | 'value' | 'onChange' | 'inputMode'>;

/**
 * useNumberField와 함께 쓰는 숫자 입력칸. type="number" 대신 문자열 칸 + 숫자 키패드(inputMode)라서
 * 칸을 비울 수 있고, 숫자 외 문자와 앞자리 0은 입력할 때 정리된다.
 * 안내 문구는 칸 옆 단위 글자 아래에 둘 수 있게 NumberFieldError로 따로 그린다
 */
export function NumberInput({ id, field, ...props }: InputProps & { id: string; field: NumberField }) {
  return (
    <input id={id} type="text" inputMode="numeric" autoComplete="off" value={field.text}
      onChange={(e) => field.change(e.target.value)}
      aria-invalid={field.error !== null} aria-describedby={field.error ? `${id}-error` : undefined}
      {...props} />
  );
}

export function NumberFieldError({ id, field }: { id: string; field: NumberField }) {
  if (!field.error) return null;
  return <span id={`${id}-error`} className="text-xs font-normal text-destructive">{field.error}</span>;
}
