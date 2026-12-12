// 이메일 인증 코드 입력 정리

export const CODE_LENGTH = 6;
/** 재발송 버튼 대기 시간. 서버 제한(사용자당 60초에 1번)과 같다 */
export const RESEND_COOLDOWN_SECONDS = 60;

/** 숫자만 남기고 6자리까지. 메일에서 "123 456"처럼 붙여 넣어도 "123456"이 된다 */
export function normalizeCode(input: string): string {
  return input.replace(/\D/g, '').slice(0, CODE_LENGTH);
}

export function isCompleteCode(code: string): boolean {
  return new RegExp(`^\\d{${CODE_LENGTH}}$`).test(code);
}

/** 재발송 버튼 문구: 기다리는 중이면 남은 초를 보여 준다 */
export function resendLabel(secondsLeft: number): string {
  return secondsLeft > 0 ? `코드 다시 받기 (${secondsLeft}초)` : '코드 다시 받기';
}
