import { useId, useState } from 'react';
import {
  activateClass, deactivateClass, enrollStudent, replaceSchedules, unenrollStudent, updateClass, type AcademyClass,
  type ClassSlotInput, type Student,
} from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import type { StoreMember } from '@/api/store';
import { INPUT } from '@/components/coupon/coupon-shared';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { gradeLabel, slotsError, slotsFromSchedules, timetableSummary, WEEKDAYS } from '@/lib/academy';
import { ACADEMY_WORDS } from '@/lib/orgTerms';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';

// 수업 하나 관리: 이름·담당 강사, 요일 시간표(적용 시작일부터 교체), 수강 학생, 운영 중지/재개
export function ClassEditor({ storeId, academyClass, teachers, students, today, onChanged, defaultOpen = false }: {
  storeId: number;
  academyClass: AcademyClass;
  teachers: StoreMember[];
  /** 수강 중인 학생 전체 (수업에 넣을 후보) */
  students: Student[];
  today: string;
  onChanged: (updated: AcademyClass) => void;
  /** 처음부터 관리(수정)를 펼친다: 시간표에서 이 수업을 눌러 들어왔을 때 */
  defaultOpen?: boolean;
}) {
  const fieldId = useId();
  const c = academyClass;
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [open, setOpen] = useState(defaultOpen);
  const [name, setName] = useState(c.name);
  const [teacherId, setTeacherId] = useState<number | ''>(c.teacherMemberId ?? '');
  const [effectiveFrom, setEffectiveFrom] = useState(today);
  const [slots, setSlots] = useState<ClassSlotInput[]>(() => slotsFromSchedules(c.schedules, today));
  const [addStudentId, setAddStudentId] = useState<number | ''>('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);
  const summary = timetableSummary(c.schedules, today);
  const slotProblem = slotsError(slots);
  const enrolledIds = new Set(c.students.map((s) => s.studentId));
  const candidates = students.filter((s) => !enrolledIds.has(s.studentId));

  const run = async (action: () => Promise<AcademyClass>) => {
    setBusy(true);
    setError(null);
    try {
      onChanged(await action());
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  const setSlot = (i: number, patch: Partial<ClassSlotInput>) =>
    setSlots((all) => all.map((s, j) => (j === i ? { ...s, ...patch } : s)));

  const toggleActive = async () => {
    if (c.active && !(await confirm({
      title: `${c.name}의 운영을 멈출까요?`, description: '내일부터 시간표가 없어지고, 수강 학생은 오늘까지로 끝나요.',
      confirmLabel: '운영 중지', danger: true,
    }))) return;
    void run(() => (c.active ? deactivateClass(storeId, c.classId) : activateClass(storeId, c.classId)));
  };

  return (
    <li id={`class-${c.classId}`} className="flex scroll-mt-6 flex-col gap-3 rounded-2xl border border-border p-4" data-testid="class-editor">
      {confirmDialog}
      <div className="flex flex-wrap items-center gap-2">
        <p className="font-semibold">{c.name}</p>
        {!c.active && <span className="rounded-full bg-foreground/5 px-2 py-0.5 text-xs text-muted-foreground">운영 중지</span>}
        <span className="text-xs text-muted-foreground">
          {c.teacherName ? `담당 ${c.teacherName}` : '담당 없음'} · 학생 {c.students.length}명
        </span>
        <button type="button" className={`${buttonStyles.secondary} ml-auto`} onClick={() => setOpen((v) => !v)}
          aria-expanded={open}>
          {open ? '접기' : '관리'}
        </button>
      </div>
      <p className="text-sm tabular-nums">{summary.current}</p>
      {summary.upcoming && <p className="text-xs text-amber-700 dark:text-amber-300">{summary.upcoming}</p>}

      {open && (
        <div className="flex flex-col gap-5 border-t border-border pt-4">
          <div className="flex flex-wrap items-end gap-3">
            <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
              <label htmlFor={`${fieldId}-name`}>{ACADEMY_WORDS.lesson} 이름</label>
              <input id={`${fieldId}-name`} value={name} onChange={(e) => setName(e.target.value)} maxLength={50} className={`${INPUT} text-foreground`} />
            </div>
            <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
              <label htmlFor={`${fieldId}-teacher`}>담당 강사</label>
              <select id={`${fieldId}-teacher`} value={teacherId} onChange={(e) => setTeacherId(e.target.value === '' ? '' : Number(e.target.value))}
                className={`${INPUT} text-foreground`}>
                <option value="">담당 없음</option>
                {teachers.map((t) => <option key={t.memberId} value={t.memberId}>{t.name}</option>)}
              </select>
            </div>
            <button type="button" disabled={busy || name.trim() === ''} className={buttonStyles.secondary}
              onClick={() => void run(() => updateClass(storeId, c.classId, {
                name: name.trim(), teacherMemberId: teacherId === '' ? null : teacherId,
              }))}>
              저장
            </button>
          </div>

          {c.active && (
            <fieldset className="flex flex-col gap-2">
              <legend className="mb-1 text-sm font-semibold">요일 시간표</legend>
              <p className="text-xs text-muted-foreground">적용 시작일 전날까지는 지금 시간표 그대로예요. 지난 날짜 기록은 바뀌지 않아요.</p>
              {slots.map((s, i) => (
                <div key={i} className="flex flex-wrap items-center gap-2" data-testid="slot-row">
                  <label htmlFor={`${fieldId}-slot-${i}-day`} className="text-xs text-muted-foreground">요일</label>
                  <select id={`${fieldId}-slot-${i}-day`} value={s.dayOfWeek} onChange={(e) => setSlot(i, { dayOfWeek: Number(e.target.value) })}
                    className={`${INPUT} text-foreground`}>
                    {WEEKDAYS.map((d, j) => <option key={d} value={j + 1}>{d}요일</option>)}
                  </select>
                  <label htmlFor={`${fieldId}-slot-${i}-start`} className="text-xs text-muted-foreground">시작</label>
                  <input id={`${fieldId}-slot-${i}-start`} type="time" value={s.startTime} onChange={(e) => setSlot(i, { startTime: e.target.value })}
                    className={`${INPUT} text-foreground`} />
                  <label htmlFor={`${fieldId}-slot-${i}-end`} className="text-xs text-muted-foreground">종료</label>
                  <input id={`${fieldId}-slot-${i}-end`} type="time" value={s.endTime} onChange={(e) => setSlot(i, { endTime: e.target.value })}
                    className={`${INPUT} text-foreground`} />
                  <button type="button" className={buttonStyles.secondary} onClick={() => setSlots((all) => all.filter((_, j) => j !== i))}>
                    빼기
                  </button>
                </div>
              ))}
              <div className="flex flex-wrap items-end gap-3">
                <button type="button" className={buttonStyles.secondary}
                  onClick={() => setSlots((all) => [...all, { dayOfWeek: 1, startTime: '15:00', endTime: '16:00' }])}>
                  + 수업 추가
                </button>
                <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
                  <label htmlFor={`${fieldId}-effective-from`}>적용 시작일</label>
                  <input id={`${fieldId}-effective-from`} type="date" min={today} value={effectiveFrom} onChange={(e) => setEffectiveFrom(e.target.value)}
                    className={`${INPUT} text-foreground`} />
                </div>
                <button type="button" disabled={busy || slotProblem !== null} className={buttonStyles.primarySmall}
                  onClick={() => void run(() => replaceSchedules(storeId, c.classId, effectiveFrom, slots))}>
                  시간표 저장
                </button>
              </div>
              {slotProblem && slots.length > 0 && <p className="text-xs text-destructive">{slotProblem}</p>}
            </fieldset>
          )}

          <section className="flex flex-col gap-2">
            <h3 className="text-sm font-semibold">수강 학생</h3>
            {c.students.length === 0 && <p className="text-sm text-muted-foreground">아직 학생이 없어요.</p>}
            <ul className="flex flex-wrap gap-1.5 text-sm">
              {c.students.map((s) => (
                <li key={s.studentId} className="flex items-center gap-1 rounded-full bg-foreground/5 py-0.5 pl-2.5 pr-1">
                  {s.name} <span className="text-xs text-muted-foreground">{gradeLabel(s.grade)}</span>
                  <button type="button" aria-label={`${s.name} 수강 종료`} disabled={busy}
                    className="rounded-full px-1.5 text-muted-foreground hover:bg-destructive/10 hover:text-destructive"
                    onClick={() => void run(() => unenrollStudent(storeId, c.classId, s.studentId))}>
                    ×
                  </button>
                </li>
              ))}
            </ul>
            {c.active && candidates.length > 0 && (
              <div className="flex flex-wrap items-center gap-2">
                <label htmlFor={`${fieldId}-add-student`} className="text-xs text-muted-foreground">넣을 학생</label>
                <select id={`${fieldId}-add-student`} value={addStudentId}
                  onChange={(e) => setAddStudentId(e.target.value === '' ? '' : Number(e.target.value))}
                  className={`${INPUT} text-foreground`}>
                  <option value="">학생 고르기</option>
                  {candidates.map((s) => <option key={s.studentId} value={s.studentId}>{s.name} ({gradeLabel(s.grade)})</option>)}
                </select>
                <button type="button" disabled={busy || addStudentId === ''} className={buttonStyles.secondary}
                  onClick={() => {
                    if (addStudentId === '') return;
                    void run(() => enrollStudent(storeId, c.classId, addStudentId));
                    setAddStudentId('');
                  }}>
                  {ACADEMY_WORDS.lesson}에 넣기
                </button>
              </div>
            )}
          </section>

          <FormError message={error?.message} details={error?.details} />
          <div>
            <button type="button" disabled={busy} className={c.active ? buttonStyles.danger : buttonStyles.secondary}
              onClick={() => void toggleActive()}>
              {c.active ? '운영 중지' : '다시 운영'}
            </button>
          </div>
        </div>
      )}
    </li>
  );
}
