import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { Plus, Search } from 'lucide-react';
import {
  getAcademySettings, getClasses, getPurgePending, getStudentGroups, getStudents, type AcademyClass, type Student, type StudentGroup,
  type StudentPin, type StudentStatus,
} from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import type { MyStore } from '@/api/store';
import { AcademyShell } from '@/components/academy/academy-shell';
import { PinReveal } from '@/components/academy/pin-card';
import { StudentAttendancePanel } from '@/components/academy/student-attendance-panel';
import { StudentDetailPanel } from '@/components/academy/student-detail';
import { StudentGroupsPanel } from '@/components/academy/student-groups-panel';
import { StudentRegisterForm } from '@/components/academy/student-register-form';
import { INPUT } from '@/components/coupon/coupon-shared';
import { EmptyRoster } from '@/components/illustrations/empty-roster';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { EmptyState } from '@/components/ui/empty-state';
import { Section } from '@/components/ui/section';
import { Sheet, SheetContent, SheetTitle } from '@/components/ui/sheet';
import { LoadingBlock } from '@/components/ui/skeleton';
import { Stat, StatRow } from '@/components/ui/stat';
import { ACADEMY_WORDS } from '@/lib/orgTerms';
import { gradeLabel, STUDENT_STATUS_LABEL } from '@/lib/academy';
import { seoulToday } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { DESKTOP_QUERY, useMediaQuery } from '@/lib/useMediaQuery';

const STATUS_TABS: StudentStatus[] = ['ACTIVE', 'LEFT', 'CONSENT_WITHDRAWN'];

/**
 * 학생 (원장·실장): 등록(서면 동의 + PIN 발급), 목록·검색·수업·소속 반 필터, 상세(수정·PIN 재발급·퇴원·동의 철회), 소속 반 관리.
 * 데스크톱(lg 이상)은 왼쪽 목록 | 오른쪽 상세·출석 달력, 그보다 좁으면 학생을 누르면 오른쪽 시트에 상세가 열린다 (설계 ui-refresh 1.3)
 */
export default function StudentsPage() {
  const storeId = Number(useParams().storeId);
  const [registering, setRegistering] = useState(false);
  return (
    <AcademyShell storeId={storeId} current="students" title="학생" require="manager" wide
      header={{
        description: '학생을 등록하면 출석 PIN이 발급되고, 입구 태블릿으로 출석해요.',
        action: () => !registering && (
          <button type="button" className={`${buttonStyles.primary} flex items-center gap-1.5`} onClick={() => setRegistering(true)}>
            <Plus className="h-4 w-4" aria-hidden="true" /> 학생 등록
          </button>
        ),
      }}>
      {(store) => <Students store={store} registering={registering} onRegistering={setRegistering} />}
    </AcademyShell>
  );
}

function Students({ store, registering, onRegistering }: {
  store: MyStore;
  registering: boolean;
  onRegistering: (open: boolean) => void;
}) {
  const storeId = store.storeId;
  const handleError = useApiErrorHandler();
  const desktop = useMediaQuery(DESKTOP_QUERY);
  const [status, setStatus] = useState<StudentStatus>('ACTIVE');
  const [classId, setClassId] = useState<number | ''>('');
  const [groupId, setGroupId] = useState<number | ''>('');
  const [groups, setGroups] = useState<StudentGroup[]>([]);
  const [q, setQ] = useState('');
  const [students, setStudents] = useState<Student[] | null>(null);
  const [counts, setCounts] = useState<{ active: number; pending: number } | null>(null);
  const [classes, setClasses] = useState<AcademyClass[]>([]);
  const [recommendSix, setRecommendSix] = useState(false);
  const [purgePending, setPurgePending] = useState(0);
  const [selected, setSelected] = useState<number | null>(null);
  const [issued, setIssued] = useState<StudentPin | null>(null);
  const [restored, setRestored] = useState(false);
  const [version, setVersion] = useState(0);
  const [error, setError] = useState<ErrorView | null>(null);

  // 목록: 필터가 바뀌거나 등록·수정하면 다시 불러온다
  const [listVersion, setListVersion] = useState(0);
  useEffect(() => {
    let ignore = false;
    getStudents(storeId, { status, ...(classId !== '' && { classId }), ...(groupId !== '' && { groupId }), q })
      .then((result) => {
        if (ignore) return;
        setStudents(result);
        setError(null);
      })
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [classId, groupId, handleError, q, status, storeId, version, listVersion]);

  useEffect(() => {
    getClasses(storeId).then(setClasses).catch(() => undefined);
    getStudentGroups(storeId).then((result) => {
      setGroups(result);
      // 닫은 소속 반으로 거르고 있었다면 필터를 푼다
      setGroupId((current) => (current !== '' && !result.some((g) => g.groupId === current) ? '' : current));
    }).catch(() => undefined);
    getAcademySettings(storeId).then((s) => setRecommendSix(s.recommendSixDigitPin)).catch(() => undefined);
    getPurgePending(storeId).then((p) => setPurgePending(p.count)).catch(() => undefined);
    // 위쪽 숫자: 수강 중 / 동의 대기 (필터와 상관없이 학원 전체)
    Promise.all([getStudents(storeId, { status: 'ACTIVE' }), getStudents(storeId, { status: 'PENDING_CONSENT' })])
      .then(([active, pending]) => setCounts({ active: active.length, pending: pending.length }))
      .catch(() => undefined);
  }, [storeId, version, listVersion]);

  const changed = () => setVersion((v) => v + 1);
  const showPin = (pin: StudentPin, options?: { restored?: boolean }) => {
    setIssued(pin);
    setRestored(options?.restored ?? false);
    changed();
  };
  const registered = (pin: StudentPin) => {
    onRegistering(false);
    showPin(pin);
  };

  const filtered = q.trim() !== '' || classId !== '' || groupId !== '' || status !== 'ACTIVE';
  const detail = selected !== null && (
    <>
      <StudentDetailPanel key={`${selected}-${version}`} storeId={storeId} studentId={selected} groups={groups} today={seoulToday()}
        academyName={store.name} onChanged={() => setListVersion((v) => v + 1)} onPinIssued={showPin}
        onClose={desktop ? () => setSelected(null) : undefined} />
      <StudentAttendancePanel key={`attendance-${selected}`} storeId={storeId} studentId={selected} today={seoulToday()} />
    </>
  );
  const selectedName = students?.find((s) => s.studentId === selected)?.name;

  return (
    <>
      {issued && <PinReveal issued={issued} academyName={store.name} restored={restored} onClose={() => setIssued(null)} />}
      {/* PIN 카드를 인쇄할 때는 카드만 나오게 나머지는 숨긴다 */}
      <div className={`flex flex-col gap-6 md:gap-8 ${issued ? 'print:hidden' : ''}`}>
        {recommendSix && (
          <p role="status" data-testid="six-digit-pin-notice"
            className="rounded-2xl bg-amber-500/10 px-4 py-3 text-sm text-amber-800 dark:text-amber-300">
            수강 중인 학생이 50명을 넘었어요. 남의 번호를 우연히 맞히기 쉬워지니 <strong className="font-medium">6자리 PIN을 권해요</strong>.{' '}
            {store.role === 'OWNER'
              ? <Link to={`/stores/${storeId}/manage#academy-settings`} className="underline">학원 설정에서 바꾸기</Link>
              : '원장님께 학원 설정 변경을 요청하세요.'}
          </p>
        )}
        {purgePending > 0 && (
          <p role="status" data-testid="purge-pending-notice"
            className="rounded-2xl bg-foreground/5 px-4 py-3 text-sm text-muted-foreground">
            보관 기간이 끝난 학생 {purgePending}명 · 파기 대기. 목록에서는 빠졌고, 기록은 곧 지워져요.
          </p>
        )}
        {counts && (
          <StatRow label="학생 요약">
            <Stat label="수강 중" value={counts.active} unit="명" tone="accent" />
            <Stat label="동의 대기" value={counts.pending} unit="명" />
          </StatRow>
        )}
        {registering && (
          <StudentRegisterForm storeId={storeId} classes={classes} groups={groups} today={seoulToday()}
            onRegistered={registered} onCancel={() => onRegistering(false)} />
        )}
        <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,2fr)_minmax(0,3fr)]" data-testid="students-layout">
          <Section title="학생 목록" action={
            <div role="tablist" aria-label="학생 상태" className="flex gap-1 rounded-2xl bg-foreground/5 p-1">
              {STATUS_TABS.map((s) => (
                <button key={s} type="button" role="tab" aria-selected={status === s} onClick={() => setStatus(s)}
                  className={`rounded-xl px-3 py-1 text-sm font-medium ${status === s ? 'bg-background shadow-sm' : 'text-muted-foreground'}`}>
                  {STUDENT_STATUS_LABEL[s]}
                </button>
              ))}
            </div>
          }>
            <div className="flex flex-col gap-4">
              <FormError message={error?.message} details={error?.details} />
              {/* 검색 한 줄, 그 아래 반·소속 반 필터를 나란히. 라벨은 필터 바로 위라 칸이 좁아도 따로 꺾이지 않는다 */}
              <div className="flex flex-col gap-2" data-testid="student-filters">
                <div className="relative">
                  <Search aria-hidden className="absolute left-3 top-3 h-4 w-4 text-muted-foreground" />
                  <input id="student-search" aria-label="이름 검색" value={q} onChange={(e) => setQ(e.target.value)} placeholder="이름 검색"
                    className={`${INPUT} w-full pl-9 text-foreground`} />
                </div>
                <div className={`grid gap-2 ${groups.length > 0 ? 'grid-cols-2' : 'grid-cols-1'}`}>
                  <div className="flex min-w-0 flex-col gap-1">
                    <label htmlFor="student-class-filter" className="whitespace-nowrap text-xs text-muted-foreground">{ACADEMY_WORDS.lesson}</label>
                    <select id="student-class-filter" value={classId} onChange={(e) => setClassId(e.target.value === '' ? '' : Number(e.target.value))}
                      className={`${INPUT} w-full min-w-0 text-foreground`}>
                      <option value="">모든 {ACADEMY_WORDS.lesson}</option>
                      {classes.map((c) => <option key={c.classId} value={c.classId}>{c.name}</option>)}
                    </select>
                  </div>
                  {groups.length > 0 && (
                    <div className="flex min-w-0 flex-col gap-1">
                      <label htmlFor="student-group-filter" className="whitespace-nowrap text-xs text-muted-foreground">소속 반</label>
                      <select id="student-group-filter" value={groupId}
                        onChange={(e) => setGroupId(e.target.value === '' ? '' : Number(e.target.value))}
                        className={`${INPUT} w-full min-w-0 text-foreground`}>
                        <option value="">모든 소속 반</option>
                        {groups.map((g) => <option key={g.groupId} value={g.groupId}>{g.name}</option>)}
                      </select>
                    </div>
                  )}
                </div>
              </div>
              {students === null && !error && <LoadingBlock />}
              {students?.length === 0 && (filtered
                ? <p className="text-sm text-muted-foreground">이 조건의 학생이 없어요.</p>
                : (
                  <EmptyState illustration={EmptyRoster} title="아직 학생이 없어요"
                    description="학생을 등록하면 PIN이 발급되고 태블릿으로 출석할 수 있어요."
                    action={!registering && (
                      <button type="button" className={buttonStyles.primarySmall} onClick={() => onRegistering(true)}>학생 등록</button>
                    )} />
                ))}
              {/* 데스크톱은 목록이 길어도 상세와 나란히 보이게 목록만 따로 스크롤 */}
              <ul className="flex flex-col gap-2 md:gap-0 md:divide-y md:divide-border lg:max-h-[70vh] lg:overflow-y-auto" data-testid="student-list">
                {students?.map((s) => (
                  <li key={s.studentId}>
                    <button type="button" onClick={() => setSelected(s.studentId)} data-testid="student-row"
                      aria-pressed={selected === s.studentId}
                      className={`flex w-full flex-col gap-1 rounded-2xl border border-border px-3 py-2.5 text-left text-sm hover:bg-foreground/5 md:flex-row md:flex-wrap md:items-center md:gap-2 md:rounded-xl md:border-0 md:px-2 ${
                        selected === s.studentId ? 'bg-accent-soft' : ''}`}>
                      <span className="flex flex-wrap items-center gap-2">
                        <span className="font-medium">{s.name}</span>
                        <span className="text-xs text-muted-foreground">{gradeLabel(s.grade)}</span>
                        {s.group && <span className="rounded-md bg-foreground/5 px-1.5 py-0.5 text-xs" data-testid="student-group">{s.group.name}</span>}
                      </span>
                      <span className="text-xs text-muted-foreground md:ml-auto">
                        {s.classes.length > 0 ? s.classes.map((c) => c.name).join(', ') : `${ACADEMY_WORDS.lesson} 없음`}
                      </span>
                    </button>
                  </li>
                ))}
              </ul>
            </div>
          </Section>
          {desktop && (
            <div className="flex flex-col gap-6" data-testid="student-detail-column">
              {detail || (
                <p className="rounded-2xl border border-dashed border-border px-4 py-10 text-center text-sm text-muted-foreground">
                  왼쪽 목록에서 학생을 고르면 상세와 출석 달력이 여기에 나와요.
                </p>
              )}
            </div>
          )}
        </div>
        <StudentGroupsPanel storeId={storeId} groups={groups} onChanged={changed} />
      </div>
      {/* 좁은 화면: 상세를 오른쪽 시트로 (닫으면 목록 그대로) */}
      {!desktop && (
        <Sheet open={selected !== null} onOpenChange={(open) => !open && setSelected(null)}>
          <SheetContent side="right" aria-describedby={undefined} data-testid="student-sheet"
            className="w-full! gap-6 overflow-y-auto p-4 pt-12 sm:max-w-xl!">
            <SheetTitle className="sr-only">{selectedName ? `${selectedName} 학생` : '학생'}</SheetTitle>
            {detail}
          </SheetContent>
        </Sheet>
      )}
    </>
  );
}
