import React, { useCallback, useEffect, useState } from 'react';
import { useParams } from 'react-router';
import { createClass, getClasses, getStudents, type AcademyClass, type Student } from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import { getMembers, type StoreMember } from '@/api/store';
import { AcademyShell } from '@/components/academy/academy-shell';
import { ClassEditor } from '@/components/academy/class-editor';
import { HolidaysPanel } from '@/components/academy/holidays-panel';
import { INPUT } from '@/components/coupon/coupon-shared';
import { Panel } from '@/components/ui/app-shell';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { seoulToday } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

// 반·시간표 (원장·실장): 반 만들기, 반마다 담당·요일 시간표·수강 학생, 휴원·휴강
export default function ClassesPage() {
  const storeId = Number(useParams().storeId);
  return (
    <AcademyShell storeId={storeId} current="classes" title="반·시간표" require="manager">
      {() => <Classes storeId={storeId} />}
    </AcademyShell>
  );
}

function Classes({ storeId }: { storeId: number }) {
  const handleError = useApiErrorHandler();
  const today = seoulToday();
  const [classes, setClasses] = useState<AcademyClass[] | null>(null);
  const [showInactive, setShowInactive] = useState(false);
  const [teachers, setTeachers] = useState<StoreMember[]>([]);
  const [students, setStudents] = useState<Student[]>([]);
  const [name, setName] = useState('');
  const [teacherId, setTeacherId] = useState<number | ''>('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);

  const load = useCallback(() => getClasses(storeId, showInactive).then(setClasses)
    .catch((e: unknown) => setError(handleError(e))), [handleError, showInactive, storeId]);

  useEffect(() => {
    void load();
  }, [load]);

  useEffect(() => {
    getMembers(storeId, 'ACTIVE').then(setTeachers).catch(() => undefined);
    getStudents(storeId).then(setStudents).catch(() => undefined);
  }, [storeId]);

  const create = async (event: React.FormEvent) => {
    event.preventDefault();
    if (name.trim() === '' || busy) return;
    setBusy(true);
    setError(null);
    try {
      await createClass(storeId, { name: name.trim(), teacherMemberId: teacherId === '' ? null : teacherId });
      setName('');
      setTeacherId('');
      await load();
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  const replace = (updated: AcademyClass) =>
    setClasses((all) => all?.map((c) => (c.classId === updated.classId ? updated : c)) ?? all);

  return (
    <>
      <Panel title="반" action={
        <label htmlFor="show-inactive" className="flex cursor-pointer items-center gap-2 text-sm text-muted-foreground">
          <input id="show-inactive" type="checkbox" checked={showInactive} onChange={(e) => setShowInactive(e.target.checked)}
            className="accent-violet-600" />
          운영 중지한 반도 보기
        </label>
      }>
        <div className="flex flex-col gap-5">
          <form className="flex flex-wrap items-end gap-3" onSubmit={create}>
            <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
              <label htmlFor="new-class-name">새 반 이름</label>
              <input id="new-class-name" value={name} onChange={(e) => setName(e.target.value)} maxLength={50} placeholder="예: 초등 수학 A"
                className={`${INPUT} text-foreground`} />
            </div>
            <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
              <label htmlFor="new-class-teacher">담당 강사</label>
              <select id="new-class-teacher" value={teacherId} onChange={(e) => setTeacherId(e.target.value === '' ? '' : Number(e.target.value))}
                className={`${INPUT} text-foreground`}>
                <option value="">담당 없음</option>
                {teachers.map((t) => <option key={t.memberId} value={t.memberId}>{t.name}</option>)}
              </select>
            </div>
            <button type="submit" disabled={busy || name.trim() === ''} className={buttonStyles.primarySmall}>반 만들기</button>
          </form>
          <FormError message={error?.message} details={error?.details} />
          {classes === null && !error && <p className="text-sm text-muted-foreground">불러오는 중...</p>}
          {classes?.length === 0 && <p className="text-sm text-muted-foreground">아직 반이 없어요.</p>}
          <ul className="flex flex-col gap-3">
            {classes?.map((c) => (
              <ClassEditor key={c.classId} storeId={storeId} academyClass={c} teachers={teachers} students={students}
                today={today} onChanged={replace} />
            ))}
          </ul>
        </div>
      </Panel>
      <HolidaysPanel storeId={storeId} classes={(classes ?? []).filter((c) => c.active)} today={today} />
    </>
  );
}
