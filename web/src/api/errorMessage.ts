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
};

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
