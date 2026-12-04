import { useCallback } from 'react';
import { inlineForbiddenMessage } from '@/lib/correction';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

/**
 * 수정·승인 화면의 에러 처리: 매니저가 사장님 기록을 고치거나 본인 요청을 승인하려 한 403은
 * 그 자리에 문구로 보여 주고, 나머지는 공통 처리(로그인·매장 선택 화면 이동 포함)를 따른다
 */
export function useCorrectionErrorHandler() {
  const handleError = useApiErrorHandler();
  return useCallback((error: unknown): string | null => inlineForbiddenMessage(error) ?? handleError(error)?.message ?? null,
    [handleError]);
}
