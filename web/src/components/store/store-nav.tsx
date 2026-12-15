import { Link } from 'react-router';
import type { MyStore } from '@/api/store';
import { RoleBadge } from '@/components/ui/app-shell';
import { canManageStore } from '@/lib/storeRole';
import { termsFor } from '@/lib/orgTerms';
import { OrgTermsProvider } from '@/components/ui/org-terms-provider';

type Section = 'work' | 'schedules' | 'attendance' | 'coupons' | 'payroll' | 'manage';

// label: [관리자, 직원]. 쿠폰은 관리자에게 "쿠폰 관리", 직원에게 "내 쿠폰" (같은 화면, 역할별 탭).
// 급여는 시급·인건비가 OWNER 전용이라 사장님에게만 "급여", 매니저·직원에게는 "내 명세서"
const SECTIONS: { key: Section; label: [string, string]; ownerLabel?: string; path: string; managerOnly: boolean }[] = [
  { key: 'work', label: ['근무', '근무'], path: 'work', managerOnly: false },
  { key: 'schedules', label: ['근무표', '근무표'], path: 'schedules', managerOnly: true },
  { key: 'attendance', label: ['출퇴근 현황', '출퇴근 현황'], path: 'attendance', managerOnly: true },
  { key: 'coupons', label: ['쿠폰 관리', '내 쿠폰'], path: 'coupons', managerOnly: false },
  { key: 'payroll', label: ['내 명세서', '내 명세서'], ownerLabel: '급여', path: 'payroll', managerOnly: false },
  { key: 'manage', label: ['관리', '관리'], path: 'manage', managerOnly: true },
];

// 매장 하위 화면 상단 이동 링크. 관리자 전용 메뉴는 MANAGER 이상에게만 보인다
export function StoreNav({ store, current }: { store: MyStore; current: Section }) {
  const manageable = canManageStore(store.role, store.status);
  const terms = termsFor(store.type);
  const labelOf = (s: (typeof SECTIONS)[number]) => s.key === 'manage'
    ? `${terms.org} 관리`
    : (store.role === 'OWNER' && s.ownerLabel) || s.label[manageable ? 0 : 1];
  // 배지(사장님/원장님)가 AppShell 밖에서 그려져도 이 조직의 용어를 쓰도록
  return (
    <OrgTermsProvider type={store.type}>
    <span className="flex flex-wrap items-center gap-2">
      <Link to="/stores" className="text-violet-500 hover:underline">내 일터</Link>
      {SECTIONS.filter((s) => manageable || !s.managerOnly).map((s) => (
        <span key={s.key} className="flex items-center gap-2">
          <span>·</span>
          {s.key === current ? (
            <span aria-current="page" className="font-medium text-foreground">{labelOf(s)}</span>
          ) : (
            <Link to={`/stores/${store.storeId}/${s.path}`} className="text-violet-500 hover:underline">
              {labelOf(s)}
            </Link>
          )}
        </span>
      ))}
      <RoleBadge role={store.role} />
    </span>
    </OrgTermsProvider>
  );
}
