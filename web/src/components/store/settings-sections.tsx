import type { ReactNode } from 'react';
import type { MyStore } from '@/api/store';
import { AcademySettingsPanel } from '@/components/academy/academy-settings-panel';
import { KioskDevicesPanel } from '@/components/academy/kiosk-devices-panel';
import { AttendanceSettingsPanel } from '@/components/store/attendance-settings-panel';
import { InvitationPanel } from '@/components/store/invitation-panel';
import { MemberPanel } from '@/components/store/member-panel';
import { PaySettingsPanel } from '@/components/store/pay-settings-panel';
import { termsFor } from '@/lib/orgTerms';

export interface SettingsSection {
  id: string;
  label: string;
  node: ReactNode;
}

/**
 * 설정 화면 섹션. 학원은 자주 쓰는 순서(초대 → 구성원 → 출석 태블릿 → 학원 설정 → 근태 → 급여, 설계 ui-refresh 3.2)이고
 * 데스크톱에서 왼쪽 목차를 둔다. 매장은 지금 순서 그대로 (PR 3d에서 정리)
 */
export function settingsSections(store: MyStore): SettingsSection[] {
  const storeId = store.storeId;
  const owner = store.role === 'OWNER';
  const terms = termsFor(store.type);
  const invitation = { id: 'invitation', label: '초대 코드', node: <InvitationPanel storeId={storeId} /> };
  const members = { id: 'members', label: terms.member, node: <MemberPanel storeId={storeId} myRole={store.role} /> };
  const attendance = { id: 'attendance-settings', label: '근태 설정', node: <AttendanceSettingsPanel storeId={storeId} /> };
  const pay = { id: 'pay-settings', label: '급여 설정', node: <PaySettingsPanel storeId={storeId} /> };
  if (store.type !== 'ACADEMY') return [invitation, members, ...(owner ? [attendance, pay] : [])];
  return [
    invitation,
    members,
    { id: 'kiosk-devices', label: '출석 태블릿', node: <KioskDevicesPanel storeId={storeId} /> },
    ...(owner ? [
      { id: 'academy-settings', label: '학원 설정', node: <AcademySettingsPanel storeId={storeId} /> },
      attendance,
      pay,
    ] : []),
  ];
}
