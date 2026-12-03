import { ApiError } from '@/api/client';

export interface ErrorView {
  message: string;
  details: string[];
}

const FIELD_LABELS: Record<string, string> = {
  email: '이메일',
  password: '비밀번호',
  name: '이름',
  phone: '휴대폰 번호',
  businessNumber: '사업자번호',
  address: '주소',
  code: '초대 코드',
  maxUses: '최대 사용 횟수',
  expiresInDays: '유효 기간',
  memberId: '직원',
  startAt: '시작 시각',
  endAt: '종료 시각',
  weekStart: '주 시작일',
  from: '시작일',
  to: '종료일',
  breakMinutes: '휴게시간',
  lateGraceMinutes: '지각 허용 시간',
  earlyLeaveGraceMinutes: '조퇴 허용 시간',
  yearMonth: '마감 월',
};

export const FORBIDDEN_MESSAGE = '권한이 없습니다.';

/**
 * 화면에서 에러를 어떻게 처리할지 정한다.
 * - login: 재발급까지 실패해 토큰이 지워진 상태(401) → 로그인 화면
 * - forbidden: 서버 storeAuth가 거부(403) → 안내 후 매장 선택 화면. 버튼 숨김은 편의용이라 실제 판단은 서버 응답을 따른다
 * - show: 그 자리에 에러 문구 표시
 */
export type ApiErrorAction = { kind: 'login' } | { kind: 'forbidden' } | { kind: 'show'; view: ErrorView };

export function classifyApiError(error: unknown): ApiErrorAction {
  if (error instanceof ApiError && error.status === 401) return { kind: 'login' };
  if (error instanceof ApiError && error.status === 403) return { kind: 'forbidden' };
  return { kind: 'show', view: toErrorView(error) };
}

// API 에러를 화면에 보여 줄 문구로 바꾼다. 입력값 오류(C001)는 필드별 사유를 함께 보여 준다
export function toErrorView(error: unknown): ErrorView {
  if (error instanceof ApiError) {
    return {
      message: error.message,
      details: error.errors.map((e) => `${FIELD_LABELS[e.field] ?? e.field}: ${e.reason}`),
    };
  }
  console.error(error);
  return { message: '알 수 없는 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.', details: [] };
}
