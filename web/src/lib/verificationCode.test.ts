import { describe, expect, it } from 'vitest';
import { isCompleteCode, normalizeCode, resendLabel } from '@/lib/verificationCode';

describe('인증 코드 입력 정리', () => {
  it('숫자만 남긴다', () => {
    expect(normalizeCode('12a3b4')).toBe('1234');
    expect(normalizeCode('１２３')).toBe(''); // 전각 숫자는 서버 규칙(^\d{6}$)에 맞지 않아 버린다
  });

  it('붙여 넣은 값의 공백·하이픈·문구를 지운다', () => {
    expect(normalizeCode(' 123 456 ')).toBe('123456');
    expect(normalizeCode('123-456')).toBe('123456');
    expect(normalizeCode('인증 코드: 654321')).toBe('654321');
  });

  it('6자리까지만 받는다', () => {
    expect(normalizeCode('1234567890')).toBe('123456');
  });

  it('6자리 숫자일 때만 완성', () => {
    expect(isCompleteCode('123456')).toBe(true);
    expect(isCompleteCode('12345')).toBe(false);
    expect(isCompleteCode('')).toBe(false);
  });
});

describe('재발송 버튼 문구', () => {
  it('기다리는 중이면 남은 초를 보여 준다', () => {
    expect(resendLabel(42)).toBe('코드 다시 받기 (42초)');
    expect(resendLabel(0)).toBe('코드 다시 받기');
  });
});
