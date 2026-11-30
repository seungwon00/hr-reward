import { describe, expect, it, vi } from 'vitest';
import { ApiError } from '@/api/client';
import { classifyApiError } from '@/api/errorMessage';

describe('classifyApiError', () => {
  it('401이면 로그인 화면으로 보낸다', () => {
    expect(classifyApiError(new ApiError(401, 'A002', '유효하지 않은 토큰입니다.'))).toEqual({ kind: 'login' });
  });

  it('403이면 권한 없음으로 처리한다', () => {
    expect(classifyApiError(new ApiError(403, 'C005', '접근 권한이 없습니다.'))).toEqual({ kind: 'forbidden' });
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
