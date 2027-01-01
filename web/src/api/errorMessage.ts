import { ApiError } from '@/api/client';

export interface ErrorView {
  message: string;
  details: string[];
}

const FIELD_LABELS: Record<string, string> = {
  email: '이메일',
  password: '비밀번호',
  newPassword: '새 비밀번호',
  name: '이름',
  phone: '휴대폰 번호',
  businessNumber: '사업자번호',
  address: '주소',
  code: '초대 코드',
  agreedTerms: '약관 동의',
  maxUses: '최대 사용 횟수',
  expiresInDays: '유효 기간',
  memberId: '대상',
  startAt: '시작 시각',
  endAt: '종료 시각',
  weekStart: '주 시작일',
  from: '시작일',
  to: '종료일',
  breakMinutes: '휴게시간',
  lateGraceMinutes: '지각 허용 시간',
  earlyLeaveGraceMinutes: '조퇴 허용 시간',
  yearMonth: '마감 월',
  workforceSize: '사업장 규모',
  payrollVisibleToEmployees: '예상 급여 보여 주기',
  payDay: '지급일',
  payMonthOffset: '지급 달',
  hourlyWage: '시급',
  effectiveFrom: '적용 시작일',
  deductionType: '공제 방식',
  weeklyHoliday: '주휴일',
  grade: '학년',
  birthDate: '생년월일',
  'consent.received': '서면 동의 확인',
  'consent.guardianName': '보호자 이름',
  'consent.evidenceNote': '동의서 보관 위치',
  guardianName: '보호자 이름',
  evidenceNote: '동의서 보관 위치',
  slots: '시간표',
  teacherMemberId: '담당 강사',
  retentionDaysAfterLeave: '퇴원 후 보관 기간',
};

export const FORBIDDEN_MESSAGE = '권한이 없습니다.';

/** 대타 구하기 에러(W006~W013)는 화면 말투로 바꿔 보여 준다 */
const CODE_MESSAGES: Record<string, string> = {
  W006: '대타 요청을 찾을 수 없어요.',
  W007: '이미 대타를 구하고 있는 근무예요.',
  W008: '이미 처리된 대타 요청이에요.',
  W009: '이미 시작한 근무예요.',
  W010: '내 근무는 받을 수 없어요.',
  W011: '지금 확정된 대타만 되돌릴 수 있어요.',
  W012: '대타를 올린 사람이나 관리자만 취소할 수 있어요.',
  W013: '방금 바뀌었어요. 새로고침할게요.',
  Y002: '같은 날짜에 적용되는 시급이 이미 있어요.',
  Y003: '근태가 마감된 기간에 적용되는 시급은 바꿀 수 없어요.',
  Y004: '이곳은 예상 급여를 보여 주지 않아요.',
  Y005: '임금명세서를 찾을 수 없어요.',
  Y006: '급여를 확정하려면 사업장 규모(5인 이상 여부)를 먼저 골라 주세요.',
  // 보호자: 연결 코드 실패는 이유를 구분하지 않는다(G001)
  G001: '코드를 다시 확인해 주세요.',
  G002: '이미 연결된 자녀예요.',
  G003: '자녀 정보를 찾을 수 없어요. 연결이 해제됐거나 보관 기간이 끝났을 수 있어요.',
  G004: '보호자는 4명까지 연결할 수 있어요. 연결을 정리한 뒤 다시 발급해 주세요.',
  G005: '이미 해제된 연결이에요.',
  // 로그인: 이메일 또는 학생 계정 아이디
  A001: '아이디(이메일) 또는 비밀번호가 맞지 않아요.',
  A013: '학생 계정은 학생 화면만 쓸 수 있어요.',
  // 학생 계정
  L001: '코드를 다시 확인해 주세요. 만료됐거나 이미 쓴 코드일 수 있어요.',
  L002: '이미 학생 계정이 있어요.',
  L003: '이미 쓰고 있는 아이디예요. 다른 아이디를 골라 주세요.',
  L004: '이 학생 계정은 여기서 관리할 수 없어요.',
  L005: '만 14세 미만은 보호자가, 만 14세 이상은 학원에서 받은 코드로 학생이 직접 만들어요.',
  L006: '학생 계정을 찾을 수 없어요.',
  L007: '안내가 바뀌었어요. 새 안내를 확인하고 다시 동의해 주세요.',
  L008: '지금 비밀번호가 맞지 않아요.',
  E001: '볼 수 있는 학생 정보가 없어요. 학원 연결이 끝났거나 보관 기간이 지났을 수 있어요.',
  N001: '이미 지금 동의서로 동의했어요.',
  N003: '동의서가 바뀌었어요. 새 동의서를 확인하고 다시 동의해 주세요.',
};

/**
 * 화면에서 에러를 어떻게 처리할지 정한다.
 * - login: 재발급까지 실패해 토큰이 지워진 상태(401) → 로그인 화면
 * - forbidden: 서버 storeAuth가 거부(403) → 안내 후 매장 선택 화면. 버튼 숨김은 편의용이라 실제 판단은 서버 응답을 따른다
 * - show: 그 자리에 에러 문구 표시
 */
export type ApiErrorAction = { kind: 'login' } | { kind: 'forbidden' } | { kind: 'show'; view: ErrorView };

/** 이메일 인증이 필요한 기능(매장 만들기)의 403. 권한이 사라진 게 아니라 그 자리에서 안내한다 */
export const EMAIL_NOT_VERIFIED = 'A008';

/** 매장이 예상 급여를 숨긴 403. 매장 권한이 사라진 게 아니라 예상 급여 카드만 그리지 않는다 */
export const PAYROLL_HIDDEN = 'Y004';

/** 대타 취소 권한(W012)·예상 급여 숨김(Y004) 403도 매장 권한이 사라진 게 아니라 그 자리에서 안내한다 */
const SHOW_IN_PLACE_403 = new Set([EMAIL_NOT_VERIFIED, 'W012', PAYROLL_HIDDEN]);

export function classifyApiError(error: unknown): ApiErrorAction {
  if (error instanceof ApiError && error.status === 401) return { kind: 'login' };
  if (error instanceof ApiError && error.status === 403 && !SHOW_IN_PLACE_403.has(error.code)) return { kind: 'forbidden' };
  return { kind: 'show', view: toErrorView(error) };
}

/**
 * 요청 횟수 초과(429) 문구. Retry-After(초)를 "N분 후"로 바꾼다 (1분 미만은 "N초 후").
 * 헤더를 못 읽었으면(배포 환경에서 CORS로 노출되지 않는 경우 등) 서버 문구를 그대로 쓴다
 */
export function tooManyRequestsMessage(retryAfterSeconds: number | null, fallback: string): string {
  if (retryAfterSeconds === null) return fallback;
  const wait = retryAfterSeconds < 60
    ? `${Math.max(retryAfterSeconds, 1)}초`
    : `${Math.ceil(retryAfterSeconds / 60)}분`;
  return `요청이 너무 많습니다. ${wait} 후 다시 시도해 주세요.`;
}

// API 에러를 화면에 보여 줄 문구로 바꾼다. 입력값 오류(C001)는 필드별 사유를 함께 보여 준다
export function toErrorView(error: unknown): ErrorView {
  if (error instanceof ApiError && error.status === 429) {
    return { message: tooManyRequestsMessage(error.retryAfterSeconds, error.message), details: [] };
  }
  if (error instanceof ApiError) {
    return {
      message: CODE_MESSAGES[error.code] ?? error.message,
      details: error.errors.map((e) => `${FIELD_LABELS[e.field] ?? e.field}: ${e.reason}`),
    };
  }
  console.error(error);
  return { message: '알 수 없는 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.', details: [] };
}
