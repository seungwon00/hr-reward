import React, { useCallback, useEffect, useState } from 'react';
import { useParams, useSearchParams } from 'react-router';
import { createClass, getClasses, getStudents, type AcademyClass, type Student } from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import { getMembers, type StoreMember } from '@/api/store';
import { AcademyShell } from '@/components/academy/academy-shell';
import { ClassEditor } from '@/components/academy/class-editor';
import { HolidaysPanel } from '@/components/academy/holidays-panel';
import { LessonTimetable } from '@/components/academy/lesson-timetable';
import { LessonYearView } from '@/components/academy/lesson-year-view';
import { ViewSwitch, type CalendarView } from '@/components/calendar/calendar-header';
import { INPUT } from '@/components/coupon/coupon-shared';
import { EmptyTimetable } from '@/components/illustrations/empty-timetable';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { EmptyState } from '@/components/ui/empty-state';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { Stat, StatRow } from '@/components/ui/stat';
import { weeklySessionCount } from '@/lib/academy';
import { ACADEMY_WORDS, josa } from '@/lib/orgTerms';
import { seoulToday } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

// 수업·시간표 (원장·실장): 주간 시간표(기본) / 목록(수업 만들기, 수업마다 담당·요일 시간표·수강 학생), 휴원·휴강

const W = ACADEMY_WORDS;

/** 보기: 시간표(기본) / 목록 / 연간. 주소 ?view=list|year, 없거나 모르는 값이면 시간표 */
type LessonsView = 'timetable' | 'list' | 'year';
const LESSONS_VIEWS: CalendarView<LessonsView>[] = [
  { key: 'timetable', label: '시간표' },
  { key: 'list', label: '목록' },
  { key: 'year', label: '연간' },
];
const lessonsViewOf = (value: string | null): LessonsView => (value === 'list' || value === 'year' ? value : 'timetable');

/** 연간 달력에서 날짜를 누르면: 아래 휴원·휴강 등록으로 옮겨 날짜 칸에 초점 (등록은 그 화면에서) */
const goToHolidays = () => {
  document.getElementById('academy-holidays')?.scrollIntoView?.({ block: 'start' });
  document.getElementById('holiday-date')?.focus();
};

/** "수업 만들기": 새 수업 이름 칸(목록 보기)으로 */
const focusNewClass = () => {
  const input = document.getElementById('new-class-name');
  input?.scrollIntoView?.({ block: 'center' });
  input?.focus();
};
export default function ClassesPage() {
  const storeId = Number(useParams().storeId);
  return (
    <AcademyShell storeId={storeId} current="classes" title={W.lessonsMenu} require="manager"
      header={{
        description: `${W.lesson}마다 담당 강사·요일 시간표·수강 학생을 정해요. 휴원일도 여기서 정해요.`,
        action: () => <NewLessonButton />,
      }}>
      {() => <Classes storeId={storeId} />}
    </AcademyShell>
  );
}

/** 헤더 주요 버튼 "수업 만들기": 목록 보기로 바꾸고(?view=list) 새 수업 이름 칸으로 (new=1은 한 번 쓰고 지운다) */
function NewLessonButton() {
  const [, setParams] = useSearchParams();
  return (
    <button type="button" className={buttonStyles.primary}
      onClick={() => setParams((prev) => {
        const updated = new URLSearchParams(prev);
        updated.set('view', 'list');
        updated.set('new', '1');
        return updated;
      }, { replace: true })}>
      {W.lesson} 만들기
    </button>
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
  const [params, setParams] = useSearchParams();
  const view = lessonsViewOf(params.get('view'));
  const setView = (next: LessonsView) => setParams((prev) => {
    const updated = new URLSearchParams(prev);
    if (next === 'timetable') updated.delete('view');
    else updated.set('view', next);
    if (next !== 'year') updated.delete('year');
    return updated;
  }, { replace: true });
  // 시간표에서 고른 수업: 목록으로 바꿔 그 수업 관리(수정)를 펼친다
  const [openClassId, setOpenClassId] = useState<number | null>(null);
  // "수업 만들기"(헤더·시간표 빈 화면): 목록으로 바꾼 뒤 이름 칸으로
  const focusNew = params.get('new') === '1';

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

  useEffect(() => {
    if (view !== 'list') return;
    if (focusNew) {
      focusNewClass();
      setParams((prev) => {
        const updated = new URLSearchParams(prev);
        updated.delete('new');
        return updated;
      }, { replace: true });
    } else if (openClassId !== null) {
      document.getElementById(`class-${openClassId}`)?.scrollIntoView?.({ block: 'start' });
    }
  }, [view, focusNew, openClassId, setParams]);

  const startNew = () => setParams((prev) => {
    const updated = new URLSearchParams(prev);
    updated.set('view', 'list');
    updated.set('new', '1');
    return updated;
  }, { replace: true });

  const active = (classes ?? []).filter((c) => c.active);
  const emptyLessons = (
    <EmptyState illustration={EmptyTimetable} title={`아직 ${josa(W.lesson, '이')} 없어요`}
      description={`${josa(W.lesson, '을')} 만들고 요일·시간을 정하면 오늘 출석 화면에 수업이 나와요.`}
      action={<button type="button" className={buttonStyles.primarySmall} onClick={startNew}>{W.lesson} 만들기</button>} />
  );
  return (
    <>
      {classes && (
        <StatRow label={`${W.lesson} 요약`}>
          <Stat label={`운영 중인 ${W.lesson}`} value={active.length} unit="개" tone="accent" />
          <Stat label="이번 주 수업" value={weeklySessionCount(classes, today)} unit="번" />
        </StatRow>
      )}
      {view === 'timetable' && (
        <Section title="주간 시간표">
          {classes === null && !error && <LoadingBlock />}
          <FormError message={error?.message} details={error?.details} />
          {classes && (
            <LessonTimetable classes={classes} today={today} teacherFilter empty={emptyLessons}
              views={LESSONS_VIEWS} view={view} onViewChange={setView}
              onOpen={(c) => { setOpenClassId(c.classId); setView('list'); }} />
          )}
        </Section>
      )}
      {view === 'year' && (
        <Section title="연간 달력">
          <LessonYearView storeId={storeId} classes={classes ?? []} views={LESSONS_VIEWS} view={view} onViewChange={setView}
            onSelectDate={goToHolidays} />
        </Section>
      )}
      {/* 목록 보기: 시간표 머리와 같은 보기 전환을 목록 위에 */}
      {view === 'list' && <ViewSwitch views={LESSONS_VIEWS} view={view} onChange={setView} label={`${W.lessonsMenu} 보기`} />}
      {view === 'list' && (
        <Section title={W.lesson} action={
          <label htmlFor="show-inactive" className="flex cursor-pointer items-center gap-2 text-sm text-muted-foreground">
            <input id="show-inactive" type="checkbox" checked={showInactive} onChange={(e) => setShowInactive(e.target.checked)}
              className="accent-violet-600" />
            운영 중지한 {W.lesson}도 보기
          </label>
        }>
          <div className="flex flex-col gap-5">
            <FormError message={error?.message} details={error?.details} />
            <form className="flex flex-wrap items-end gap-3" onSubmit={create}>
              <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
                <label htmlFor="new-class-name">새 {W.lesson} 이름</label>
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
              <button type="submit" disabled={busy || name.trim() === ''} className={buttonStyles.primarySmall}>{W.lesson} 만들기</button>
            </form>
            {classes === null && !error && <LoadingBlock />}
            {classes?.length === 0 && (showInactive
              ? <p className="text-sm text-muted-foreground">{josa(W.lesson, '이')} 없어요.</p>
              : (
                <EmptyState illustration={EmptyTimetable} title={`아직 ${josa(W.lesson, '이')} 없어요`}
                  description={`${josa(W.lesson, '을')} 만들고 요일·시간을 정하면 오늘 출석 화면에 수업이 나와요.`}
                  action={<button type="button" className={buttonStyles.primarySmall} onClick={focusNewClass}>{W.lesson} 만들기</button>} />
              ))}
            <ul className="flex flex-col gap-3">
              {classes?.map((c) => (
                <ClassEditor key={c.classId} storeId={storeId} academyClass={c} teachers={teachers} students={students}
                  today={today} onChanged={replace} defaultOpen={c.classId === openClassId} />
              ))}
            </ul>
          </div>
        </Section>
      )}
      <HolidaysPanel storeId={storeId} classes={(classes ?? []).filter((c) => c.active)} today={today} />
    </>
  );
}
