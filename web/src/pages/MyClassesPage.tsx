import { useEffect, useState } from 'react';
import { useParams } from 'react-router';
import { getMyClasses, type AcademyClass } from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import { AcademyShell } from '@/components/academy/academy-shell';
import { ClassSummary } from '@/components/academy/class-card';
import { TodayBoardPanel } from '@/components/academy/today-board';
import { EmptyRoster } from '@/components/illustrations/empty-roster';
import { FormError } from '@/components/ui/auth-shared';
import { EmptyState } from '@/components/ui/empty-state';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { seoulToday } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useOrgTerms } from '@/lib/useOrgTerms';

// 강사: 담당 반의 오늘 출석과 반·학생 (조회만)
export default function MyClassesPage() {
  const storeId = Number(useParams().storeId);
  return (
    <AcademyShell storeId={storeId} current="my-classes" title="담당 반" require="member"
      header={{ description: '맡은 반의 오늘 출석과 학생을 봐요.' }}>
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

  return (
    <Section title="담당 반">
      <FormError message={error?.message} details={error?.details} />
      {classes === null && !error && <LoadingBlock />}
      {/* 강사는 반을 만들 수 없어 버튼 대신 누구에게 요청할지 안내 */}
      {classes?.length === 0 && (
        <EmptyState illustration={EmptyRoster} title="맡은 반이 없어요"
          description={`${terms.owner}이 반에 담당 ${terms.member}로 지정하면 여기에 보여요.`} />
      )}
      <div className="flex flex-col gap-3">
        {classes?.map((c) => <ClassSummary key={c.classId} academyClass={c} today={seoulToday()} />)}
      </div>
    </Section>
  );
}
