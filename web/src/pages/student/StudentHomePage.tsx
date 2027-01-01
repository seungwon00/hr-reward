import { useEffect, useState } from 'react';
import { ApiError } from '@/api/client';
import { toErrorView, type ErrorView } from '@/api/errorMessage';
import { getMyAttendance, getMyCoupons, getMyPoints, getStudentMe, type StudentMe } from '@/api/studentAccount';
import { ChildAttendanceCalendar } from '@/components/guardian/child-attendance';
import { ChildRewards } from '@/components/guardian/child-rewards';
import { STUDENT_ACCOUNT_SECTION_ID, StudentAccountPanel } from '@/components/student/student-account-panel';
import { AppShell } from '@/components/ui/app-shell';
import { FormError } from '@/components/ui/auth-shared';
import { PageHeader } from '@/components/ui/page-header';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { todayLabel } from '@/lib/guardian';
import { seoulToday } from '@/lib/schedule';
import { temporaryPasswordHint } from '@/lib/studentAccount';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

// 학생 계정 화면: 오늘 등원·하원, 출석 달력, 포인트·쿠폰(보호자가 보는 자녀 화면과 같은 본문), 내 학생 계정.
// 볼 수 없으면(404: 학원 연결이 끝났거나 보관 기간이 지남) 안내만
export default function StudentHomePage() {
  const handleError = useApiErrorHandler();
  const [student, setStudent] = useState<StudentMe | null>(null);
  const [unavailable, setUnavailable] = useState<string | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [hint, setHint] = useState(() => temporaryPasswordHint.get());

  useEffect(() => {
    let ignore = false;
    getStudentMe()
      .then((result) => !ignore && setStudent(result))
      .catch((e: unknown) => {
        if (ignore) return;
        if (e instanceof ApiError && e.status === 404) setUnavailable(toErrorView(e).message);
        else setError(handleError(e));
      });
    return () => {
      ignore = true;
    };
  }, [handleError]);

  const dismissHint = () => {
    temporaryPasswordHint.set(false);
    setHint(false);
  };

  return (
    <AppShell storeType="ACADEMY"
      header={<PageHeader eyebrow={student?.academyName} title={student?.name ?? '학생 계정'} description="내 출석과 포인트·쿠폰이에요." />}>
      <FormError message={error?.message} details={error?.details} />
      {unavailable && (
        <Section title="학생 정보">
          <p className="text-sm text-muted-foreground" data-testid="student-unavailable">{unavailable}</p>
        </Section>
      )}
      {!student && !unavailable && !error && <LoadingBlock lines={4} />}
      {student && (
        <>
          {student.manageable && hint && (
            <div role="status" data-testid="temporary-password-hint"
              className="flex flex-wrap items-center gap-3 rounded-2xl bg-amber-500/10 px-4 py-3 text-sm text-amber-800 dark:text-amber-200">
              <p className="flex-1">학원에서 받은 임시 비밀번호로 로그인했다면, 다른 사람이 모르게 지금 비밀번호를 바꿔 주세요.</p>
              <a href={`#${STUDENT_ACCOUNT_SECTION_ID}`} className="font-medium underline">비밀번호 바꾸기</a>
              <button type="button" className="font-medium underline" onClick={dismissHint}>닫기</button>
            </div>
          )}
          <Section title="오늘">
            <p data-testid="student-today">{student.status === 'LEFT' ? '퇴원했어요. 지난 기록만 볼 수 있어요.' : todayLabel(student.today)}</p>
          </Section>
          <ChildAttendanceCalendar today={seoulToday()} load={getMyAttendance} />
          <ChildRewards loadPoints={getMyPoints} loadCoupons={getMyCoupons} />
          <StudentAccountPanel student={student} />
        </>
      )}
    </AppShell>
  );
}
