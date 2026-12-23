import { useEffect, useState } from 'react';
import type { ErrorView } from '@/api/errorMessage';
import {
  approveMember, changeMemberRole, getMembers, rejectMember, resignMember,
  type MemberStatus, type StoreMember, type StoreRole,
} from '@/api/store';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { RoleBadge } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { canChangeRole, canResign } from '@/lib/storeRole';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm, type ConfirmOptions } from '@/lib/useConfirm';
import { josa } from '@/lib/orgTerms';
import { useOrgTerms } from '@/lib/useOrgTerms';

const TABS: { status: MemberStatus; label: string }[] = [
  { status: 'PENDING', label: '승인 대기' },
  { status: 'ACTIVE', label: '근무 중' },
];

const formatDate = (value: string | null) => (value ? new Date(value).toLocaleDateString('ko-KR') : '-');

type MemberLists = Record<'PENDING' | 'ACTIVE', StoreMember[]>;

const loadLists = async (storeId: number): Promise<MemberLists> => {
  const [pending, active] = await Promise.all([getMembers(storeId, 'PENDING'), getMembers(storeId, 'ACTIVE')]);
  return { PENDING: pending, ACTIVE: active };
};

export function MemberPanel({ storeId, myRole }: { storeId: number; myRole: StoreRole }) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [tab, setTab] = useState<MemberStatus>('PENDING');
  // 탭에 인원수를 보여 주려고 두 목록을 함께 불러온다. 승인하면 두 목록이 모두 바뀌므로 동작 후에도 함께 다시 불러온다
  const [lists, setLists] = useState<MemberLists | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [busyId, setBusyId] = useState<number | null>(null);

  useEffect(() => {
    let ignore = false;
    loadLists(storeId)
      .then((result) => !ignore && setLists(result))
      .catch((e: unknown) => {
        if (ignore) return;
        setError(handleError(e));
        setLists({ PENDING: [], ACTIVE: [] });
      });
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  const changeTab = (status: MemberStatus) => {
    setError(null);
    setTab(status);
  };

  const members = lists ? lists[tab as keyof MemberLists] : null;

  const act = async (memberId: number, action: () => Promise<unknown>, confirmOptions?: ConfirmOptions) => {
    if (confirmOptions && !(await confirm(confirmOptions))) return;
    setError(null);
    setBusyId(memberId);
    try {
      await action();
      setLists(await loadLists(storeId));
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusyId(null);
    }
  };

  const tabs = (
    <div role="tablist" className="flex gap-1 rounded-2xl bg-foreground/5 p-1">
      {TABS.map(({ status, label }) => (
        <button key={status} type="button" role="tab" aria-selected={tab === status}
          onClick={() => changeTab(status)}
          className={`rounded-xl px-4 py-1.5 text-sm font-medium transition-colors ${
            tab === status ? 'bg-background shadow-sm' : 'text-muted-foreground hover:text-foreground'
          }`}>
          {label}
          {lists && <span className="ml-1.5 tabular-nums text-violet-600">{lists[status as keyof MemberLists].length}</span>}
        </button>
      ))}
    </div>
  );

  return (
    <Section title={terms.member} action={tabs}>
    {confirmDialog}
      <div className="flex flex-col gap-4">
        <FormError message={error?.message} details={error?.details} />

        {members === null && <LoadingBlock lines={2} />}
        {members?.length === 0 && (
          <p className="text-sm text-muted-foreground">
            {tab === 'PENDING' ? '승인을 기다리는 신청이 없어요.' : `근무 중인 ${josa(terms.member, '이')} 없어요.`}
          </p>
        )}

        {members && members.length > 0 && (
          <ul className="divide-y divide-border">
            {members.map((member) => {
              const busy = busyId === member.memberId;
              const id = member.memberId;
              return (
                <li key={id} data-testid="member-row" className="flex flex-wrap items-center justify-between gap-3 py-4">
                  <div className="flex flex-col gap-1">
                    <div className="flex items-center gap-2">
                      <span className="font-medium">{member.name}</span>
                      {/* 신청자는 항상 직원으로 들어오므로 승인 대기 목록에서는 역할 배지를 생략 */}
                      {member.status !== 'PENDING' && <RoleBadge role={member.role} />}
                    </div>
                    <span className="text-xs text-muted-foreground">
                      {member.status === 'PENDING' ? `신청 ${formatDate(member.createdAt)}` : `승인 ${formatDate(member.approvedAt)}`}
                    </span>
                  </div>

                  <div className="flex flex-wrap gap-2">
                    {member.status === 'PENDING' && (
                      <>
                        <button type="button" disabled={busy} className={buttonStyles.primarySmall}
                          onClick={() => act(id, () => approveMember(storeId, id))}>승인</button>
                        <button type="button" disabled={busy} className={buttonStyles.danger}
                          onClick={() => act(id, () => rejectMember(storeId, id), { title: `${member.name}님의 가입 신청을 거절할까요?`, confirmLabel: '거절' })}>거절</button>
                      </>
                    )}
                    {member.status === 'ACTIVE' && canChangeRole(myRole, member.role) && (
                      member.role === 'MANAGER' ? (
                        <button type="button" disabled={busy} className={buttonStyles.secondary}
                          onClick={() => act(id, () => changeMemberRole(storeId, id, 'EMPLOYEE'))}>매니저 해제</button>
                      ) : (
                        <button type="button" disabled={busy} className={buttonStyles.secondary}
                          onClick={() => act(id, () => changeMemberRole(storeId, id, 'MANAGER'))}>매니저 지정</button>
                      )
                    )}
                    {member.status === 'ACTIVE' && canResign(myRole, member.role) && (
                      <button type="button" disabled={busy} className={buttonStyles.danger}
                        onClick={() => act(id, () => resignMember(storeId, id), { title: `${member.name}님을 퇴사 처리할까요?`, confirmLabel: '퇴사 처리', danger: true })}>퇴사 처리</button>
                    )}
                  </div>
                </li>
              );
            })}
          </ul>
        )}
      </div>
    </Section>
  );
}
