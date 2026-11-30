import { useCallback } from 'react';
import { useNavigate } from 'react-router';
import { classifyApiError, FORBIDDEN_MESSAGE, type ErrorView } from '@/api/errorMessage';

/**
 * 로그인 이후 화면 공통 API 에러 처리.
 * 401이면 로그인 화면, 403이면 "권한이 없습니다" 안내와 함께 매장 선택 화면으로 보내고 null을 반환한다.
 * 그 외에는 화면에 보여 줄 ErrorView를 반환한다.
 */
export function useApiErrorHandler() {
  const navigate = useNavigate();
  return useCallback((error: unknown): ErrorView | null => {
    const action = classifyApiError(error);
    if (action.kind === 'login') {
      navigate('/login', { replace: true });
      return null;
    }
    if (action.kind === 'forbidden') {
      navigate('/stores', { replace: true, state: { alert: FORBIDDEN_MESSAGE } });
      return null;
    }
    return action.view;
  }, [navigate]);
}
