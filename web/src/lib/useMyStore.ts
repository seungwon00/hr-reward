import { useEffect, useState } from 'react';
import type { ErrorView } from '@/api/errorMessage';
import { getMyStores, type MyStore } from '@/api/store';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

/**
 * 매장 하위 화면에서 내 역할·상태를 확인한다. store가 undefined면 불러오는 중, null이면 소속 아님.
 * 화면을 미리 막는 용도이고, 그 사이 권한이 바뀌면 각 API의 403을 공통 처리가 받는다
 */
export function useMyStore(storeId: number) {
  const handleError = useApiErrorHandler();
  const [store, setStore] = useState<MyStore | null | undefined>(undefined);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    getMyStores()
      .then((stores) => !ignore && setStore(stores.find((s) => s.storeId === storeId) ?? null))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  return { store, error };
}
