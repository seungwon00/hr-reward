import { describe, expect, it, vi } from 'vitest';
import { ApiError } from '@/api/client';
import { classifyApiError, tooManyRequestsMessage, toErrorView } from '@/api/errorMessage';

describe('요청 횟수 초과(429) 문구', () => {
  const fallback = '요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.';

  it('Retry-After를 분 단위로 올림해서 보여 준다', () => {
    expect(tooManyRequestsMessage(60, fallback)).toBe('요청이 너무 많습니다. 1분 후 다시 시도해 주세요.');
    expect(tooManyRequestsMessage(61, fallback)).toBe('요청이 너무 많습니다. 2분 후 다시 시도해 주세요.');
    expect(tooManyRequestsMessage(3600, fallback)).toBe('요청이 너무 많습니다. 60분 후 다시 시도해 주세요.');
  });

  it('1분 미만은 초 단위로 보여 준다 (0초면 1초)', () => {
    expect(tooManyRequestsMessage(59, fallback)).toBe('요청이 너무 많습니다. 59초 후 다시 시도해 주세요.');
    expect(tooManyRequestsMessage(0, fallback)).toBe('요청이 너무 많습니다. 1초 후 다시 시도해 주세요.');
  });

  it('Retry-After가 없으면 서버 문구를 그대로 쓴다', () => {
    expect(tooManyRequestsMessage(null, fallback)).toBe(fallback);
  });

  it('toErrorView는 429를 대기 시간 문구로 바꾼다', () => {
    const error = new ApiError(429, 'C008', fallback, [], 1800);

    expect(toErrorView(error)).toEqual({ message: '요청이 너무 많습니다. 30분 후 다시 시도해 주세요.', details: [] });
  });
});

describe('classifyApiError', () => {
  it('401이면 로그인 화면으로 보낸다', () => {
    expect(classifyApiError(new ApiError(401, 'A002', '유효하지 않은 토큰입니다.'))).toEqual({ kind: 'login' });
  });

  it('403이면 권한 없음으로 처리한다', () => {
    expect(classifyApiError(new ApiError(403, 'C005', '접근 권한이 없습니다.'))).toEqual({ kind: 'forbidden' });
  });

  it('이메일 미인증(A008) 403은 권한 없음이 아니라 그 자리에서 보여 준다', () => {
    expect(classifyApiError(new ApiError(403, 'A008', '이메일 인증 후 이용할 수 있습니다.')))
      .toMatchObject({ kind: 'show', view: { message: '이메일 인증 후 이용할 수 있습니다.' } });
  });

  it('그 외 API 에러는 메시지와 필드 오류를 보여 준다', () => {
    const error = new ApiError(400, 'C001', '입력값이 올바르지 않습니다.', [{ field: 'code', reason: '공백일 수 없습니다' }]);

    expect(classifyApiError(error)).toEqual({
      kind: 'show',
      view: { message: '입력값이 올바르지 않습니다.', details: ['초대 코드: 공백일 수 없습니다'] },
    });
  });

  it('409 같은 업무 에러도 그 자리에서 보여 준다', () => {
    expect(classifyApiError(new ApiError(409, 'M004', '이미 소속되어 있거나 가입 신청 중인 매장입니다.')))
      .toMatchObject({ kind: 'show', view: { message: '이미 소속되어 있거나 가입 신청 중인 매장입니다.' } });
  });

  it('알 수 없는 에러는 일반 문구로 보여 준다', () => {
    vi.spyOn(console, 'error').mockImplementation(() => {});

    expect(classifyApiError(new Error('boom'))).toMatchObject({ kind: 'show' });
  });
});

describe('대타 에러 문구 (W006~W013)', () => {
  it.each([
    ['W006', 404, '대타 요청을 찾을 수 없어요.'],
    ['W007', 409, '이미 대타를 구하고 있는 근무예요.'],
    ['W008', 409, '이미 처리된 대타 요청이에요.'],
    ['W009', 409, '이미 시작한 근무예요.'],
    ['W010', 409, '내 근무는 받을 수 없어요.'],
    ['W011', 409, '지금 확정된 대타만 되돌릴 수 있어요.'],
    ['W013', 409, '방금 바뀌었어요. 새로고침할게요.'],
  ])('%s', (code, status, message) => {
    expect(toErrorView(new ApiError(status, code, '서버 문구'))).toEqual({ message, details: [] });
  });

  it('취소 권한 없음(W012)은 403이지만 매장 선택 화면으로 보내지 않고 그 자리에서 안내한다', () => {
    expect(classifyApiError(new ApiError(403, 'W012', '서버 문구'))).toEqual({
      kind: 'show',
      view: { message: '대타를 올린 사람이나 관리자만 취소할 수 있어요.', details: [] },
    });
  });

  it('예상 급여 숨김(Y004)도 403이지만 그 자리에서 처리한다 (매장 권한은 그대로)', () => {
    expect(classifyApiError(new ApiError(403, 'Y004', '서버 문구'))).toEqual({
      kind: 'show',
      view: { message: '이 매장은 예상 급여를 보여 주지 않아요.', details: [] },
    });
  });

  it('급여 에러는 화면 말투로', () => {
    expect(toErrorView(new ApiError(409, 'Y006', '서버 문구')).message)
      .toBe('급여를 확정하려면 매장 규모(5인 이상 여부)를 먼저 골라 주세요.');
    expect(toErrorView(new ApiError(409, 'Y003', '서버 문구')).message)
      .toBe('근태가 마감된 기간에 적용되는 시급은 바꿀 수 없어요.');
  });
});
