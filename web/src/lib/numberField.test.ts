import { describe, expect, it } from 'vitest';
import { numberFieldError, parseNumberText, sanitizeNumberText } from '@/lib/numberField';

describe('sanitizeNumberText', () => {
  it.each([
    ['', ''], // Backspace로 0을 지우면 빈 칸
    ['0', '0'],
    ['0100', '100'], // 0 뒤에 이어 쳐도 앞자리 0은 지운다
    ['00', '0'],
    ['007', '7'],
    ['12', '12'],
    ['1,000', '1000'], // 숫자 외 문자는 버린다
    ['-5', '5'],
    ['1.5', '15'],
    ['1e3', '13'],
    ['abc', ''],
    ['１２', ''], // 전각 숫자는 \d가 아니다
  ])('"%s" → "%s"', (raw, expected) => {
    expect(sanitizeNumberText(raw)).toBe(expected);
  });
});

describe('numberFieldError', () => {
  const rule = { min: 1, max: 31, unit: '회' };

  it('범위 안이면 없음', () => {
    expect(numberFieldError('1', rule)).toBeNull();
    expect(numberFieldError('31', rule)).toBeNull();
  });

  it('비우면 입력 안내', () => {
    expect(numberFieldError('', rule)).toBe('값을 입력해 주세요.');
  });

  it('범위를 벗어나면 범위 안내 (단위 포함)', () => {
    expect(numberFieldError('0', rule)).toBe('1회~31회 사이로 입력해 주세요.');
    expect(numberFieldError('32', rule)).toBe('1회~31회 사이로 입력해 주세요.');
    expect(numberFieldError('100', { min: 0, max: 60 })).toBe('0~60 사이로 입력해 주세요.');
  });

  it('선택 칸은 비워도 되지만 값이 있으면 범위를 지킨다', () => {
    const optional = { min: 1, max: 1000, optional: true };
    expect(numberFieldError('', optional)).toBeNull();
    expect(numberFieldError('0', optional)).toBe('1~1000 사이로 입력해 주세요.');
  });

  it('0이 허용되는 칸', () => {
    expect(numberFieldError('0', { min: 0, max: 60 })).toBeNull();
  });
});

describe('parseNumberText', () => {
  it('빈 칸은 null, 나머지는 숫자', () => {
    expect(parseNumberText('')).toBeNull();
    expect(parseNumberText('0')).toBe(0);
    expect(parseNumberText('100')).toBe(100);
  });
});
