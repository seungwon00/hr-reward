import { useEffect, useState } from 'react';
import { useParams } from 'react-router';
import { getMyClasses, type AcademyClass } from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import { AcademyShell } from '@/components/academy/academy-shell';
import { ClassSummary } from '@/components/academy/class-card';
import { TodayBoardPanel } from '@/components/academy/today-board';
import { Panel } from '@/components/ui/app-shell';
import { FormError } from '@/components/ui/auth-shared';
import { seoulToday } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

// 강사: 담당 반의 오늘 출석과 반·학생 (조회만)
export default function MyClassesPage() {
  const storeId = Number(useParams().storeId);
  return (
    <AcademyShell storeId={storeId} current="my-classes" title="담당 반" require="member">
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
    <Panel title="담당 반">
      <FormError message={error?.message} details={error?.details} />
      {classes === null && !error && <p className="text-sm text-muted-foreground">불러오는 중...</p>}
      {classes?.length === 0 && <p className="text-sm text-muted-foreground">맡은 반이 없어요. 원장님이 반에 담당 강사로 지정하면 보여요.</p>}
      <div className="flex flex-col gap-3">
        {classes?.map((c) => <ClassSummary key={c.classId} academyClass={c} today={seoulToday()} />)}
      </div>
    </Panel>
  );
}
