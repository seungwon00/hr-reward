import { Link } from 'react-router';
import type { MyStore } from '@/api/store';
import { RoleBadge } from '@/components/ui/app-shell';
import { canManageStore } from '@/lib/storeRole';

type Section = 'work' | 'schedules' | 'attendance' | 'manage';

const SECTIONS: { key: Section; label: string; path: string; managerOnly: boolean }[] = [
  { key: 'work', label: '근무', path: 'work', managerOnly: false },
  { key: 'schedules', label: '근무표', path: 'schedules', managerOnly: true },
  { key: 'attendance', label: '출퇴근 현황', path: 'attendance', managerOnly: true },
  { key: 'manage', label: '매장 관리', path: 'manage', managerOnly: true },
];

// 매장 하위 화면 상단 이동 링크. 관리자 전용 메뉴는 MANAGER 이상에게만 보인다
export function StoreNav({ store, current }: { store: MyStore; current: Section }) {
  const manageable = canManageStore(store.role, store.status);
  return (
    <span className="flex flex-wrap items-center gap-2">
      <Link to="/stores" className="text-violet-500 hover:underline">매장 선택</Link>
      {SECTIONS.filter((s) => manageable || !s.managerOnly).map((s) => (
        <span key={s.key} className="flex items-center gap-2">
          <span>·</span>
          {s.key === current ? (
            <span aria-current="page" className="font-medium text-foreground">{s.label}</span>
          ) : (
            <Link to={`/stores/${store.storeId}/${s.path}`} className="text-violet-500 hover:underline">{s.label}</Link>
          )}
        </span>
      ))}
      <RoleBadge role={store.role} />
    </span>
  );
}
