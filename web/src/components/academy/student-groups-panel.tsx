import React, { useState } from 'react';
import { ArrowDown, ArrowUp } from 'lucide-react';
import {
  closeStudentGroup, createStudentGroup, renameStudentGroup, reorderStudentGroups, type StudentGroup,
} from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import { INPUT } from '@/components/coupon/coupon-shared';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { Section } from '@/components/ui/section';
import { ACADEMY_WORDS } from '@/lib/orgTerms';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';
import { usePrompt } from '@/lib/usePrompt';

/**
 * 소속 반 관리 (원장·실장): 수업과 별개인 묶음(초등부·중등부 등). 만들기·이름 바꾸기·순서·닫기.
 * 닫으면 소속 학생은 "소속 없음"이 되므로 학생이 있으면 먼저 확인한다
 */
export function StudentGroupsPanel({ storeId, groups, onChanged }: {
  storeId: number;
  groups: StudentGroup[];
  onChanged: () => void;
}) {
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [prompt, promptDialog] = usePrompt();
  const [name, setName] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);

  const run = async (action: () => Promise<unknown>) => {
    setBusy(true);
    setError(null);
    try {
      await action();
      onChanged();
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  const create = (event: React.FormEvent) => {
    event.preventDefault();
    if (name.trim() === '' || busy) return;
    void run(async () => {
      await createStudentGroup(storeId, name.trim());
      setName('');
    });
  };

  // 다른 작업을 시작하면 지난 오류(예: 같은 이름)는 지운다
  const rename = async (group: StudentGroup) => {
    setError(null);
    const next = await prompt({
      title: `"${group.name}" 이름 바꾸기`, label: '새 이름', placeholder: group.name, maxLength: 50, required: true,
      confirmLabel: '바꾸기',
    });
    if (next === null || next === group.name) return;
    void run(() => renameStudentGroup(storeId, group.groupId, next));
  };

  const move = (index: number, offset: -1 | 1) => {
    const ids = groups.map((g) => g.groupId);
    [ids[index], ids[index + offset]] = [ids[index + offset], ids[index]];
    void run(() => reorderStudentGroups(storeId, ids));
  };

  const close = async (group: StudentGroup) => {
    setError(null);
    if (group.studentCount > 0 && !(await confirm({
      title: `"${group.name}"을(를) 닫을까요?`,
      description: `이 소속 반 학생 ${group.studentCount}명은 "소속 없음"이 돼요. 수업과 출석 기록은 그대로예요.`,
      confirmLabel: '소속 반 닫기', danger: true,
    }))) return;
    void run(() => closeStudentGroup(storeId, group.groupId));
  };

  return (
    <Section title={ACADEMY_WORDS.group} description={ACADEMY_WORDS.groupHelp}>
      {confirmDialog}
      {promptDialog}
      <div className="flex flex-col gap-4">
        <FormError message={error?.message} details={error?.details} />
        <form className="flex flex-wrap items-end gap-2" onSubmit={create}>
          <div className="flex flex-1 flex-col gap-1 text-sm font-medium text-muted-foreground">
            <label htmlFor="student-group-name">새 소속 반 이름</label>
            <input id="student-group-name" value={name} maxLength={50}
              // 이름을 고치면 "같은 이름" 같은 지난 오류는 지운다
              onChange={(e) => { setName(e.target.value); setError(null); }}
              placeholder="예: 초등부" className={`${INPUT} text-foreground`} />
          </div>
          <button type="submit" disabled={busy || name.trim() === ''} className={buttonStyles.secondary}>만들기</button>
        </form>
        {groups.length === 0 && <p className="text-sm text-muted-foreground">아직 소속 반이 없어요. 위에서 이름을 넣어 만들어 보세요.</p>}
        <ul className="flex flex-col divide-y divide-border">
          {groups.map((g, i) => (
            <li key={g.groupId} className="flex flex-wrap items-center gap-2 py-2 text-sm" data-testid="student-group-row">
              <span className="font-medium">{g.name}</span>
              <span className="text-xs text-muted-foreground">학생 {g.studentCount}명</span>
              <span className="ml-auto flex items-center gap-1">
                <button type="button" aria-label={`${g.name} 위로`} disabled={busy || i === 0} onClick={() => move(i, -1)}
                  className="rounded-lg p-1.5 hover:bg-foreground/5 disabled:opacity-30">
                  <ArrowUp className="h-4 w-4" aria-hidden="true" />
                </button>
                <button type="button" aria-label={`${g.name} 아래로`} disabled={busy || i === groups.length - 1} onClick={() => move(i, 1)}
                  className="rounded-lg p-1.5 hover:bg-foreground/5 disabled:opacity-30">
                  <ArrowDown className="h-4 w-4" aria-hidden="true" />
                </button>
                <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={() => void rename(g)}>이름 바꾸기</button>
                <button type="button" disabled={busy} className={buttonStyles.danger} onClick={() => void close(g)}>닫기</button>
              </span>
            </li>
          ))}
        </ul>
      </div>
    </Section>
  );
}
