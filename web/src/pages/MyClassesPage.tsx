import { useEffect, useState } from 'react';
import { useParams } from 'react-router';
import { getMyClasses, type AcademyClass } from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import { AcademyShell } from '@/components/academy/academy-shell';
import { ClassSummary } from '@/components/academy/class-card';
import { LessonTimetable } from '@/components/academy/lesson-timetable';
import { TodayBoardPanel } from '@/components/academy/today-board';
import { EmptyRoster } from '@/components/illustrations/empty-roster';
import { FormError } from '@/components/ui/auth-shared';
import { EmptyState } from '@/components/ui/empty-state';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { ACADEMY_WORDS, josa } from '@/lib/orgTerms';
import { seoulToday } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useOrgTerms } from '@/lib/useOrgTerms';

const W = ACADEMY_WORDS;

// 강사: 담당 수업의 주간 시간표, 오늘 출석, 수업·학생 (조회만)
export default function MyClassesPage() {
  const storeId = Number(useParams().storeId);
  return (
    <AcademyShell storeId={storeId} current="my-classes" title={W.myLessons} require="member"
      header={{ description: `맡은 ${W.lesson}의 시간표와 오늘 출석, 학생을 봐요.` }}>
      {() => (
        <>
          <TodayBoardPanel storeId={storeId} />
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
      <Section title="주간 시간표">
        <FormError message={error?.message} details={error?.details} />
        {classes === null && !error && <LoadingBlock />}
        {/* 자기 수업만 받으므로 강사 필터는 없다. 블록을 누르면 아래 그 수업 요약으로 */}
        {classes && (
          <LessonTimetable classes={classes} today={today} empty={empty}
            onOpen={(c) => document.getElementById(`lesson-${c.classId}`)?.scrollIntoView?.({ block: 'start' })} />
        )}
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
