import { useEffect, useState } from 'react';
import type { ErrorView } from '@/api/errorMessage';
import { getFormerStores } from '@/api/payroll';
import { getMyStores, type MyStore, type StoreType } from '@/api/store';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

/**
 * 급여 화면 접근: owner = 지금 사장님(인건비·시급·명세서 전부), member = 지금 직원·매니저(본인 명세서),
 * former = 퇴사한 매장에 본인 명세서가 있음(본인 명세서만, 읽기 전용), none = 볼 수 없음.
 * 화면을 미리 고르는 용도이고 최종 판단은 서버다
 */
export type PayrollAccess =
  | { kind: 'loading' }
  | { kind: 'owner' | 'member'; storeName: string; store: MyStore }
  | { kind: 'former'; storeName: string; storeType: StoreType }
  | { kind: 'none' };

export function usePayrollAccess(storeId: number) {
  const handleError = useApiErrorHandler();
  const [access, setAccess] = useState<PayrollAccess>({ kind: 'loading' });
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    (async () => {
      const store = (await getMyStores()).find((s) => s.storeId === storeId);
      if (store?.status === 'ACTIVE') {
        return { kind: store.role === 'OWNER' ? 'owner' : 'member', storeName: store.name, store } as const;
      }
      const former = (await getFormerStores()).find((s) => s.storeId === storeId);
      return former ? { kind: 'former', storeName: former.name, storeType: former.type } as const : { kind: 'none' } as const;
    })()
      .then((result) => !ignore && setAccess(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  return { access, error };
}
