import { useEffect, useState } from 'react';
import { useParams, useSearchParams } from 'react-router';
import { getMyClasses, type AcademyClass } from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import { AcademyShell } from '@/components/academy/academy-shell';
import { AttendanceNoticesPanel } from '@/components/academy/attendance-notices-panel';
import { ClassSummary } from '@/components/academy/class-card';
import { LessonTimetable } from '@/components/academy/lesson-timetable';
import { LessonYearView } from '@/components/academy/lesson-year-view';
import { TodayBoardPanel } from '@/components/academy/today-board';
import type { CalendarView } from '@/components/calendar/calendar-header';
import { EmptyRoster } from '@/components/illustrations/empty-roster';
import { FormError } from '@/components/ui/auth-shared';
import { EmptyState } from '@/components/ui/empty-state';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { ACADEMY_WORDS, josa } from '@/lib/orgTerms';
import { seoulToday } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useOrgTerms } from '@/lib/useOrgTerms';
import { canManageStore } from '@/lib/storeRole';

const W = ACADEMY_WORDS;

/** 보기: 주간 시간표(기본) / 연간(본인 수업만). 주소 ?view=year, 없거나 모르는 값이면 시간표 */
type MyLessonsView = 'timetable' | 'year';
const MY_LESSONS_VIEWS: CalendarView<MyLessonsView>[] = [
  { key: 'timetable', label: '시간표' },
  { key: 'year', label: '연간' },
];

// 강사: 담당 수업의 주간 시간표, 오늘 출석, 수업·학생 (조회만)
export default function MyClassesPage() {
  const storeId = Number(useParams().storeId);
  return (
    <AcademyShell storeId={storeId} current="my-classes" title={W.myLessons} require="member"
      header={{ description: `맡은 ${W.lesson}의 시간표와 오늘 출석, 학생을 봐요.` }}>
      {(store) => (
        <>
          <TodayBoardPanel storeId={storeId} />
          {/* 담당 수업 학생의 오늘 연락만 (서버가 거름). 처리는 원장·실장 */}
          <AttendanceNoticesPanel storeId={storeId} source={{ date: seoulToday() }}
            canDecide={canManageStore(store.role, store.status)} />
          <MyClasses storeId={storeId} />
        </>
      )}
    </AcademyShell>
  );
}

function MyClasses({ storeId }: { storeId: number }) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const today = seoulToday();
  const [classes, setClasses] = useState<AcademyClass[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [params, setParams] = useSearchParams();
  const view: MyLessonsView = params.get('view') === 'year' ? 'year' : 'timetable';
  const setView = (next: MyLessonsView) => setParams((prev) => {
    const updated = new URLSearchParams(prev);
    if (next === 'timetable') {
      updated.delete('view');
      updated.delete('year');
    } else updated.set('view', next);
    return updated;
  }, { replace: true });

  useEffect(() => {
    let ignore = false;
    getMyClasses(storeId)
      .then((result) => !ignore && setClasses(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  // 강사는 수업을 만들 수 없어 버튼 대신 누구에게 요청할지 안내
  const empty = (
    <EmptyState illustration={EmptyRoster} title={`맡은 ${josa(W.lesson, '이')} 없어요`}
      description={`${terms.owner}이 ${W.lesson}에 담당 ${terms.member}로 지정하면 여기에 보여요.`} />
  );

  return (
    <>
      <Section title={view === 'year' ? '연간 달력' : '주간 시간표'}>
        <FormError message={error?.message} details={error?.details} />
        {view === 'timetable' && classes === null && !error && <LoadingBlock />}
        {/* 자기 수업만 받으므로 강사 필터는 없다. 블록을 누르면 아래 그 수업 요약으로 */}
        {view === 'timetable' && classes && (
          <LessonTimetable classes={classes} today={today} empty={empty}
            views={MY_LESSONS_VIEWS} view={view} onViewChange={setView}
            onOpen={(c) => document.getElementById(`lesson-${c.classId}`)?.scrollIntoView?.({ block: 'start' })} />
        )}
        {view === 'year' && <LessonYearView storeId={storeId} mine views={MY_LESSONS_VIEWS} view={view} onViewChange={setView} />}
      </Section>
      {classes && classes.length > 0 && (
        <Section title={W.myLessons}>
          <div className="flex flex-col gap-3">
            {classes.map((c) => (
              <div key={c.classId} id={`lesson-${c.classId}`} className="scroll-mt-6">
                <ClassSummary academyClass={c} today={today} />
              </div>
            ))}
          </div>
        </Section>
      )}
    </>
  );
}
