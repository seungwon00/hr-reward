import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { Tablet } from 'lucide-react';
import { getClasses, type AcademyClass } from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import { AcademyShell } from '@/components/academy/academy-shell';
import { Panel } from '@/components/ui/app-shell';
import { FormError } from '@/components/ui/auth-shared';
import { hhmm, todaysClasses } from '@/lib/academy';
import { dayLabel, seoulToday } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

// 학원 원장·실장의 첫 화면. 태블릿 출석은 다음 업데이트라, 지금은 오늘 수업 목록과 안내만
export default function AcademyTodayPage() {
  const storeId = Number(useParams().storeId);
  return (
    <AcademyShell storeId={storeId} current="today" title="오늘 출석" require="manager">
      {() => <TodayContent storeId={storeId} />}
    </AcademyShell>
  );
}

function TodayContent({ storeId }: { storeId: number }) {
  const handleError = useApiErrorHandler();
  const [classes, setClasses] = useState<AcademyClass[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const today = seoulToday();

  useEffect(() => {
    let ignore = false;
    getClasses(storeId)
      .then((result) => !ignore && setClasses(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  const lessons = classes ? todaysClasses(classes, today) : [];
  return (
    <>
      <section data-testid="kiosk-coming-soon"
        className="flex items-start gap-4 rounded-3xl border border-dashed border-border p-6">
        <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl bg-foreground/5 text-muted-foreground">
          <Tablet className="h-5 w-5" />
        </span>
        <div className="flex flex-col gap-1">
          <p className="font-semibold">태블릿 출석은 다음 업데이트에서 열려요</p>
          <p className="text-sm text-muted-foreground">
            학생이 입구 태블릿에 PIN을 누르면 여기에 오늘 등원·하원과 지각·결석이 보여요.
            지금은 <Link to={`/stores/${storeId}/students`} className="text-violet-600 hover:underline">학생 등록</Link>과{' '}
            <Link to={`/stores/${storeId}/classes`} className="text-violet-600 hover:underline">반·시간표</Link>를 먼저 준비해 두세요.
          </p>
        </div>
      </section>
      <Panel title={`오늘 수업 · ${dayLabel(today)}`}>
        <FormError message={error?.message} details={error?.details} />
        {classes === null && !error && <p className="text-sm text-muted-foreground">불러오는 중...</p>}
        {classes && lessons.length === 0 && <p className="text-sm text-muted-foreground">오늘은 수업이 없어요.</p>}
        <ul className="flex flex-col divide-y divide-border">
          {lessons.map(({ academyClass, schedule }) => (
            <li key={schedule.scheduleId} className="flex flex-wrap items-center gap-3 py-3 text-sm">
              <span className="w-28 tabular-nums font-medium">{hhmm(schedule.startTime)}–{hhmm(schedule.endTime)}</span>
              <span className="font-medium">{academyClass.name}</span>
              <span className="text-muted-foreground">학생 {academyClass.students.length}명</span>
              {academyClass.teacherName && <span className="text-muted-foreground">· {academyClass.teacherName}</span>}
            </li>
          ))}
        </ul>
      </Panel>
    </>
  );
}
