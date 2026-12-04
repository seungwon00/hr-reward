import { useState } from 'react';

// 숫자 입력칸 공통 처리. 입력 중에는 문자열로 들고 있어야 칸을 비우거나("" ) 자유롭게 고칠 수 있다.
// 숫자로만 들고 있으면 빈 값이 0으로 바뀌어 Backspace로 지워지지 않고, 0 뒤에 이어 쳐서 "0100"이 된다

export interface NumberRule {
  min: number;
  max: number;
  /** 비워 둘 수 있는 칸 (예: 초대 코드 최대 사용 횟수, 비우면 무제한) */
  optional?: boolean;
  /** 안내 문구에 붙는 단위: "1~31회 사이로 입력해 주세요" */
  unit?: string;
}

/** 숫자만 남기고 앞자리 0을 지운다 ("0100" → "100", "00" → "0", "1,000" → "1000") */
export function sanitizeNumberText(raw: string): string {
  const digits = raw.replace(/\D/g, '');
  return digits.replace(/^0+(?=\d)/, '');
}

/** 칸 아래 안내 문구. 문제가 없으면 null */
export function numberFieldError(text: string, rule: NumberRule): string | null {
  if (text === '') return rule.optional ? null : '값을 입력해 주세요.';
  const value = Number(text);
  if (value < rule.min || value > rule.max) {
    const unit = rule.unit ?? '';
    return `${rule.min}${unit}~${rule.max}${unit} 사이로 입력해 주세요.`;
  }
  return null;
}

/** 빈 칸은 null */
export const parseNumberText = (text: string): number | null => (text === '' ? null : Number(text));

export interface NumberField {
  text: string;
  /** 저장할 값. 빈 칸이면 null */
  value: number | null;
  error: string | null;
  /** 사용자가 칸을 직접 고친 적이 있는지 */
  edited: boolean;
  /** 입력 이벤트용: 숫자 외 문자·앞자리 0을 정리해서 반영 */
  change: (raw: string) => void;
  /** 코드에서 값을 넣을 때 (서버 응답 반영, 기본값 맞추기). edited는 바뀌지 않는다 */
  set: (value: number | null) => void;
}

/** rule은 매 렌더마다 다시 읽으므로 범위가 다른 값에 따라 바뀌어도 된다 (예: 휴게시간 ≤ 근무 길이) */
export function useNumberField(initial: number | null, rule: NumberRule): NumberField {
  const [text, setText] = useState(initial === null ? '' : String(initial));
  const [edited, setEdited] = useState(false);
  return {
    text,
    value: parseNumberText(text),
    error: numberFieldError(text, rule),
    edited,
    change: (raw) => {
      setText(sanitizeNumberText(raw));
      setEdited(true);
    },
    set: (value) => setText(value === null ? '' : String(value)),
  };
}
