import { Navigate, useParams } from 'react-router';
import { FORBIDDEN_MESSAGE } from '@/api/errorMessage';
import { ShellError, ShellLoading } from '@/components/ui/page-state';
import AcademyTodayPage from '@/pages/AcademyTodayPage';
import StoreTodayPage from '@/pages/StoreTodayPage';
import { canManageStore } from '@/lib/storeRole';
import { useMyStore } from '@/lib/useMyStore';

// /stores/:id/today: 학원은 오늘 출석(그대로), 매장은 오늘 요약 (설계 ui-refresh 2.4, PR 3d)
export default function TodayPage() {
  const storeId = Number(useParams().storeId);
  const { store, error, retry } = useMyStore(storeId);

  if (error) return <ShellError title="오늘" error={error} onRetry={retry} wide />;
  if (store === undefined) return <ShellLoading wide />;
  if (store?.type === 'ACADEMY') return <AcademyTodayPage />;
  if (store === null || !canManageStore(store.role, store.status)) {
    return <Navigate to="/stores" replace state={{ alert: FORBIDDEN_MESSAGE }} />;
  }
  return <StoreTodayPage store={store} />;
}
