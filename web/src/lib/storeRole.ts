import type { MemberStatus, StoreRole } from '@/api/store';

// 화면에서 버튼·메뉴를 보일지 정하는 규칙. 최종 권한 검사는 서버(storeAuth)가 한다.
// 서버 규칙과 같게 유지: OWNER ⊃ MANAGER ⊃ EMPLOYEE

const LEVEL: Record<StoreRole, number> = { OWNER: 3, MANAGER: 2, EMPLOYEE: 1 };

export const ROLE_LABEL: Record<StoreRole, string> = {
  OWNER: '사장님',
  MANAGER: '매니저',
  EMPLOYEE: '직원',
};

const isAtLeast = (role: StoreRole, required: StoreRole) => LEVEL[role] >= LEVEL[required];

/** 매장 관리 화면(초대 코드, 직원 승인·거절·퇴사) 접근: 승인된 MANAGER 이상 */
export const canManageStore = (role: StoreRole, status: MemberStatus) =>
  status === 'ACTIVE' && isAtLeast(role, 'MANAGER');

/** 근무 화면(내 근무 일정): 승인된 소속이면 역할과 무관 */
export const canUseWork = (status: MemberStatus) => status === 'ACTIVE';

/** 역할 변경(MANAGER 지정/해제): OWNER만, OWNER 대상은 불가 */
export const canChangeRole = (myRole: StoreRole, target: StoreRole) =>
  myRole === 'OWNER' && target !== 'OWNER';

/** 퇴사 처리: 자기보다 낮은 역할만 (OWNER → MANAGER·EMPLOYEE, MANAGER → EMPLOYEE) */
export const canResign = (myRole: StoreRole, target: StoreRole) => LEVEL[myRole] > LEVEL[target];
