import { useCallback } from 'react';
import { useNavigate } from 'react-router';
import { classifyApiError, FORBIDDEN_MESSAGE, type ErrorView } from '@/api/errorMessage';
import { loginPath } from '@/lib/nextPath';

/**
 * 로그인 이후 화면 공통 API 에러 처리.
 * 401이면 로그인 화면(로그인 후 지금 화면으로 복귀), 403이면 "권한이 없습니다" 안내와 함께 매장 선택 화면으로 보내고 null을 반환한다.
 * 그 외에는 화면에 보여 줄 ErrorView를 반환한다.
 */
export function useApiErrorHandler() {
  const navigate = useNavigate();
  return useCallback((error: unknown): ErrorView | null => {
    const action = classifyApiError(error);
    if (action.kind === 'login') {
      // 핸들러가 바뀌지 않게 location 대신 이벤트 시점의 주소를 읽는다
      const { pathname, search, hash } = window.location;
      navigate(loginPath(pathname + search + hash), { replace: true });
      return null;
    }
    if (action.kind === 'forbidden') {
      navigate('/stores', { replace: true, state: { alert: FORBIDDEN_MESSAGE } });
      return null;
    }
    return action.view;
  }, [navigate]);
}
