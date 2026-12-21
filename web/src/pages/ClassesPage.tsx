import React, { useCallback, useEffect, useState } from 'react';
import { useParams } from 'react-router';
import { createClass, getClasses, getStudents, type AcademyClass, type Student } from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import { getMembers, type StoreMember } from '@/api/store';
import { AcademyShell } from '@/components/academy/academy-shell';
import { ClassEditor } from '@/components/academy/class-editor';
import { HolidaysPanel } from '@/components/academy/holidays-panel';
import { INPUT } from '@/components/coupon/coupon-shared';
import { EmptyTimetable } from '@/components/illustrations/empty-timetable';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { EmptyState } from '@/components/ui/empty-state';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { Stat, StatRow } from '@/components/ui/stat';
import { weeklySessionCount } from '@/lib/academy';
import { seoulToday } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

// 반·시간표 (원장·실장): 반 만들기, 반마다 담당·요일 시간표·수강 학생, 휴원·휴강

/** 헤더·빈 화면의 "반 만들기": 아래 새 반 이름 칸으로 */
const focusNewClass = () => {
  const input = document.getElementById('new-class-name');
  input?.scrollIntoView({ block: 'center' });
  input?.focus();
};
export default function ClassesPage() {
  const storeId = Number(useParams().storeId);
  return (
    <AcademyShell storeId={storeId} current="classes" title="반·시간표" require="manager"
      header={{
        description: '반마다 담당 강사·요일 시간표·수강 학생을 정해요. 휴원일도 여기서 정해요.',
        action: () => <button type="button" className={buttonStyles.primary} onClick={focusNewClass}>반 만들기</button>,
      }}>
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

  const active = (classes ?? []).filter((c) => c.active);
  return (
    <>
      {classes && (
        <StatRow label="반 요약">
          <Stat label="운영 중인 반" value={active.length} unit="개" tone="accent" />
          <Stat label="이번 주 수업" value={weeklySessionCount(classes, today)} unit="번" />
        </StatRow>
      )}
      <Section title="반" action={
        <label htmlFor="show-inactive" className="flex cursor-pointer items-center gap-2 text-sm text-muted-foreground">
          <input id="show-inactive" type="checkbox" checked={showInactive} onChange={(e) => setShowInactive(e.target.checked)}
            className="accent-violet-600" />
          운영 중지한 반도 보기
        </label>
      }>
        <div className="flex flex-col gap-5">
          <FormError message={error?.message} details={error?.details} />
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
          {classes === null && !error && <LoadingBlock />}
          {classes?.length === 0 && (showInactive
            ? <p className="text-sm text-muted-foreground">반이 없어요.</p>
            : (
              <EmptyState illustration={EmptyTimetable} title="아직 반이 없어요"
                description="반을 만들고 요일·시간을 정하면 오늘 출석 화면에 수업이 나와요."
                action={<button type="button" className={buttonStyles.primarySmall} onClick={focusNewClass}>반 만들기</button>} />
            ))}
          <ul className="flex flex-col gap-3">
            {classes?.map((c) => (
              <ClassEditor key={c.classId} storeId={storeId} academyClass={c} teachers={teachers} students={students}
                today={today} onChanged={replace} />
            ))}
          </ul>
        </div>
      </Section>
      <HolidaysPanel storeId={storeId} classes={(classes ?? []).filter((c) => c.active)} today={today} />
    </>
  );
}
