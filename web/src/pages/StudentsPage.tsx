import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { Search } from 'lucide-react';
import {
  getAcademySettings, getClasses, getStudents, type AcademyClass, type Student, type StudentPin, type StudentStatus,
} from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import type { MyStore } from '@/api/store';
import { AcademyShell } from '@/components/academy/academy-shell';
import { PinReveal } from '@/components/academy/pin-card';
import { seoulToday } from '@/lib/schedule';
import { StudentAttendancePanel } from '@/components/academy/student-attendance-panel';
import { StudentDetailPanel } from '@/components/academy/student-detail';
import { StudentRegisterForm } from '@/components/academy/student-register-form';
import { INPUT } from '@/components/coupon/coupon-shared';
import { Panel } from '@/components/ui/app-shell';
import { FormError } from '@/components/ui/auth-shared';
import { gradeLabel, STUDENT_STATUS_LABEL } from '@/lib/academy';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

const STATUS_TABS: StudentStatus[] = ['ACTIVE', 'LEFT', 'CONSENT_WITHDRAWN'];

// 학생 (원장·실장): 등록(서면 동의 + PIN 발급), 목록·검색, 상세(수정·PIN 재발급·퇴원·동의 철회)
export default function StudentsPage() {
  const storeId = Number(useParams().storeId);
  return (
    <AcademyShell storeId={storeId} current="students" title="학생" require="manager" wide>
      {(store) => <Students store={store} />}
    </AcademyShell>
  );
}

function Students({ store }: { store: MyStore }) {
  const storeId = store.storeId;
  const handleError = useApiErrorHandler();
  const [status, setStatus] = useState<StudentStatus>('ACTIVE');
  const [classId, setClassId] = useState<number | ''>('');
  const [q, setQ] = useState('');
  const [students, setStudents] = useState<Student[] | null>(null);
  const [classes, setClasses] = useState<AcademyClass[]>([]);
  const [recommendSix, setRecommendSix] = useState(false);
  const [selected, setSelected] = useState<number | null>(null);
  const [issued, setIssued] = useState<StudentPin | null>(null);
  const [version, setVersion] = useState(0);
  const [error, setError] = useState<ErrorView | null>(null);

  // 목록: 필터가 바뀌거나 등록·수정하면 다시 불러온다
  const [listVersion, setListVersion] = useState(0);
  useEffect(() => {
    let ignore = false;
    getStudents(storeId, { status, ...(classId !== '' && { classId }), q })
      .then((result) => {
        if (ignore) return;
        setStudents(result);
        setError(null);
      })
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [classId, handleError, q, status, storeId, version, listVersion]);

  useEffect(() => {
    getClasses(storeId).then(setClasses).catch(() => undefined);
    getAcademySettings(storeId).then((s) => setRecommendSix(s.recommendSixDigitPin)).catch(() => undefined);
  }, [storeId, version]);

  const changed = () => setVersion((v) => v + 1);
  const showPin = (pin: StudentPin) => {
    setIssued(pin);
    changed();
  };

  return (
    <>
      {issued && <PinReveal issued={issued} academyName={store.name} onClose={() => setIssued(null)} />}
      {/* PIN 카드를 인쇄할 때는 카드만 나오게 나머지는 숨긴다 */}
      <div className={`flex flex-col gap-8 ${issued ? 'print:hidden' : ''}`}>
        {recommendSix && (
          <p role="status" data-testid="six-digit-pin-notice"
            className="rounded-2xl bg-amber-500/10 px-4 py-3 text-sm text-amber-800 dark:text-amber-300">
            수강 중인 학생이 50명을 넘었어요. 남의 번호를 우연히 맞히기 쉬워지니 <strong className="font-medium">6자리 PIN을 권해요</strong>.{' '}
            {store.role === 'OWNER'
              ? <Link to={`/stores/${storeId}/manage#academy-settings`} className="underline">학원 설정에서 바꾸기</Link>
              : '원장님께 학원 설정 변경을 요청하세요.'}
          </p>
        )}
        <StudentRegisterForm storeId={storeId} classes={classes} onRegistered={showPin} />
        <div className="grid items-start gap-6 lg:grid-cols-[1fr_1fr]">
          <Panel title="학생 목록" action={
            <div role="tablist" className="flex gap-1 rounded-2xl bg-foreground/5 p-1">
              {STATUS_TABS.map((s) => (
                <button key={s} type="button" role="tab" aria-selected={status === s} onClick={() => setStatus(s)}
                  className={`rounded-xl px-3 py-1 text-sm font-medium ${status === s ? 'bg-background shadow-sm' : 'text-muted-foreground'}`}>
                  {STUDENT_STATUS_LABEL[s]}
                </button>
              ))}
            </div>
          }>
            <div className="flex flex-col gap-4">
              <div className="flex flex-wrap gap-2">
                <div className="relative flex-1">
                  <Search aria-hidden className="absolute left-3 top-3 h-4 w-4 text-muted-foreground" />
                  <input id="student-search" aria-label="이름 검색" value={q} onChange={(e) => setQ(e.target.value)} placeholder="이름 검색"
                    className={`${INPUT} w-full pl-9 text-foreground`} />
                </div>
                <label htmlFor="student-class-filter" className="self-center text-xs text-muted-foreground">반</label>
                <select id="student-class-filter" value={classId} onChange={(e) => setClassId(e.target.value === '' ? '' : Number(e.target.value))}
                  className={`${INPUT} text-foreground`}>
                  <option value="">모든 반</option>
                  {classes.map((c) => <option key={c.classId} value={c.classId}>{c.name}</option>)}
                </select>
              </div>
              <FormError message={error?.message} details={error?.details} />
              {students === null && !error && <p className="text-sm text-muted-foreground">불러오는 중...</p>}
              {students?.length === 0 && <p className="text-sm text-muted-foreground">학생이 없어요.</p>}
              <ul className="flex flex-col divide-y divide-border">
                {students?.map((s) => (
                  <li key={s.studentId}>
                    <button type="button" onClick={() => setSelected(s.studentId)} data-testid="student-row"
                      className={`flex w-full flex-wrap items-center gap-2 rounded-xl px-2 py-2.5 text-left text-sm hover:bg-foreground/5 ${
                        selected === s.studentId ? 'bg-violet-500/10' : ''}`}>
                      <span className="font-medium">{s.name}</span>
                      <span className="text-xs text-muted-foreground">{gradeLabel(s.grade)}</span>
                      <span className="ml-auto text-xs text-muted-foreground">
                        {s.classes.length > 0 ? s.classes.map((c) => c.name).join(', ') : '반 없음'}
                      </span>
                    </button>
                  </li>
                ))}
              </ul>
            </div>
          </Panel>
          {selected !== null && (
            <StudentDetailPanel key={`${selected}-${version}`} storeId={storeId} studentId={selected}
              onChanged={() => setListVersion((v) => v + 1)} onPinIssued={showPin} onClose={() => setSelected(null)} />
          )}
          {selected !== null && <StudentAttendancePanel key={`attendance-${selected}`} storeId={storeId} studentId={selected} today={seoulToday()} />}
        </div>
      </div>
    </>
  );
}
