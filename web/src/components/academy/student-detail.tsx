import { useEffect, useState } from 'react';
import {
  getStudent, leaveStudent, recordConsent, reissuePin, updateStudent, withdrawConsent, type Grade, type StudentDetail, type StudentGroup,
  type StudentPin,
} from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import { StudentExtraFields } from '@/components/academy/student-extra-fields';
import { AttendanceNoticesPanel } from '@/components/academy/attendance-notices-panel';
import { StudentGuardiansPanel } from '@/components/academy/student-guardians-panel';
import { INPUT } from '@/components/coupon/coupon-shared';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { ACADEMY_WORDS } from '@/lib/orgTerms';
import { birthLabel, GRADES, newestConsentsFirst, STUDENT_STATUS_LABEL } from '@/lib/academy';
import { appWithdrawal, monthDay } from '@/lib/guardian';
import { dayLabel } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';
import { usePrompt } from '@/lib/usePrompt';

const dateTime = (value: string) => `${dayLabel(value.slice(0, 10))} ${value.slice(11, 16)}`;

// 학생 상세: 이름·학년·생년월일·소속 반 수정, PIN 재발급, 퇴원, 보호자 동의 철회, 동의 기록, 보호자 연결
export function StudentDetailPanel({ storeId, studentId, groups, today, academyName = '', onChanged, onPinIssued, onClose }: {
  storeId: number;
  studentId: number;
  groups: StudentGroup[];
  /** "YYYY-MM-DD" (Asia/Seoul) — 학년 추천 기준 */
  today: string;
  /** 보호자 연결 안내문에 적는 학원 이름 */
  academyName?: string;
  onChanged: () => void;
  /** restored: 동의 철회 뒤 서면 동의를 다시 기록해 되살리며 받은 새 PIN */
  onPinIssued: (issued: StudentPin, options?: { restored?: boolean }) => void;
  /** 있으면 "닫기" 버튼 (데스크톱 오른쪽 칸. 모바일 시트는 시트의 닫기를 쓴다) */
  onClose?: () => void;
}) {
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [prompt, promptDialog] = usePrompt();
  const [detail, setDetail] = useState<StudentDetail | null>(null);
  const [name, setName] = useState('');
  const [grade, setGrade] = useState<Grade>('E1');
  const [birthDate, setBirthDate] = useState('');
  const [groupId, setGroupId] = useState<number | ''>('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    getStudent(storeId, studentId)
      .then((result) => {
        if (ignore) return;
        setDetail(result);
        setName(result.student.name);
        setGrade(result.student.grade);
        setBirthDate(result.student.birthDate ?? '');
        setGroupId(result.student.group?.groupId ?? '');
      })
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, studentId]);

  const run = async (action: () => Promise<void>) => {
    setBusy(true);
    setError(null);
    try {
      await action();
      onChanged();
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  if (!detail) {
    return <Section title="학생"><FormError message={error?.message} details={error?.details} />
      {!error && <LoadingBlock />}</Section>;
  }

  const s = detail.student;
  const active = s.status === 'ACTIVE';
  const withdrawn = s.status === 'CONSENT_WITHDRAWN';
  const byApp = appWithdrawal(detail);

  const save = () => run(async () => {
    const updated = await updateStudent(storeId, studentId, {
      name: name.trim(), grade, birthDate: birthDate || null, groupId: groupId === '' ? null : groupId,
    });
    setDetail({ ...detail, student: updated });
  });

  const reissue = async () => {
    if (!(await confirm({
      title: 'PIN을 새로 발급할까요?', description: '지금 쓰던 PIN은 바로 못 쓰게 돼요.', confirmLabel: '재발급',
    }))) return;
    void run(async () => {
      const issued = await reissuePin(storeId, studentId);
      setDetail({ ...detail, student: issued.student });
      onPinIssued(issued);
    });
  };

  const leave = async () => {
    if (!(await confirm({
      title: `${s.name} 학생을 퇴원 처리할까요?`,
      description: 'PIN을 지우고 모든 수업 수강을 오늘로 끝내요. 기록은 보관 기간이 지나면 파기돼요.',
      confirmLabel: '퇴원', danger: true,
    }))) return;
    void run(async () => {
      const updated = await leaveStudent(storeId, studentId);
      setDetail({ ...detail, student: updated });
    });
  };

  // 새 동의서(지금 문안)를 받았을 때 동의를 다시 기록한다 — 동의 철회 기록과 같은 보호자 이름 입력 흐름.
  // 철회한 학생을 파기 전에 되살리면 응답에 새 PIN이 온다 → PIN 카드를 다시 보여 준다
  const reconsent = async () => {
    const guardianName = await prompt({
      title: withdrawn ? '서면 동의를 다시 받아 되살릴까요?' : '새 동의서를 받아 동의를 다시 기록할까요?',
      description: withdrawn
        ? '보호자에게 서면 동의를 다시 받은 경우에만 기록하세요. 새 PIN이 발급되고, 수강 수업·생년월일은 다시 입력해야 해요.'
        : '보호자에게 지금 문안(생년월일 항목이 있는 동의서)으로 서면 동의를 받은 경우에만 기록하세요.',
      label: '동의한 보호자 이름', maxLength: 50, required: true, confirmLabel: '동의 기록',
    });
    if (guardianName === null) return;
    void run(async () => {
      const result = await recordConsent(storeId, studentId, { received: true, guardianName });
      setDetail(result);
      if (result.pin) onPinIssued({ student: result.student, pin: result.pin }, { restored: true });
    });
  };

  const withdraw = async () => {
    const guardianName = await prompt({
      title: '보호자 동의 철회를 기록할까요?',
      description: '바로 PIN을 지우고 수강을 끝내요. 학생 정보는 파기 대상이 돼요.',
      label: '철회를 요청한 보호자 이름', maxLength: 50, required: true, confirmLabel: '철회 기록', danger: true,
    });
    if (guardianName === null) return;
    void run(async () => setDetail(await withdrawConsent(storeId, studentId, { guardianName })));
  };

  return (
    <Section title={`${s.name} · ${STUDENT_STATUS_LABEL[s.status]}`}
      action={onClose && <button type="button" className={buttonStyles.secondary} onClick={onClose}>닫기</button>}>
      {confirmDialog}
      {promptDialog}
      <div className="flex flex-col gap-5">
        <FormError message={error?.message} details={error?.details} />
        {byApp && (
          <div role="status" data-testid="app-withdrawal-banner"
            className="flex flex-col items-start gap-2 rounded-2xl bg-amber-500/10 px-4 py-3 text-sm text-amber-800 dark:text-amber-300">
            <p>
              <strong className="font-medium">{byApp.guardianName}님이 앱에서 동의를 철회했어요</strong>
              {byApp.purgeAfter && ` · ${monthDay(byApp.purgeAfter)} 파기 예정`}
            </p>
            <p className="text-xs">파기 전에 보호자에게 서면 동의를 다시 받으면 되살릴 수 있어요 (새 PIN 발급, 수강 수업·생년월일은 다시 입력).</p>
            <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={() => void reconsent()}>
              서면 동의 다시 기록
            </button>
          </div>
        )}
        {!withdrawn && (
          <div className="flex flex-col gap-3">
            <div className="flex flex-wrap items-end gap-3">
              <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
                <label htmlFor="student-edit-name">이름</label>
                <input id="student-edit-name" value={name} onChange={(e) => setName(e.target.value)} maxLength={50} className={`${INPUT} text-foreground`} />
              </div>
              <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
                <label htmlFor="student-edit-grade">학년</label>
                <select id="student-edit-grade" value={grade} onChange={(e) => setGrade(e.target.value as Grade)} className={`${INPUT} text-foreground`}>
                  {GRADES.map((g) => <option key={g.value} value={g.value}>{g.label}</option>)}
                </select>
              </div>
              <button type="button" disabled={busy || name.trim() === ''} className={buttonStyles.secondary} onClick={() => void save()}>
                저장
              </button>
            </div>
            <StudentExtraFields idPrefix="student-edit" today={today} birthDate={birthDate} onBirthDateChange={setBirthDate}
              birthDateBlocked={detail.birthDateConsented ? undefined : (
                <div className="flex flex-col items-start gap-1.5 text-xs font-normal" data-testid="birth-date-consent-notice">
                  <p>생년월일을 넣으려면 새 동의서(v2)를 받아 다시 기록해 주세요.</p>
                  {active && (
                    <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={() => void reconsent()}>
                      동의 다시 기록
                    </button>
                  )}
                </div>
              )}
              grade={grade} onApplyGrade={setGrade} groups={groups} groupId={groupId} onGroupChange={setGroupId} />
          </div>
        )}
        <dl className="grid gap-x-4 gap-y-1 text-sm sm:grid-cols-[auto_1fr]">
          <dt className="text-muted-foreground">생년월일</dt>
          <dd>{s.birthDate ? birthLabel(s.birthDate, s.age) : '없음'}</dd>
          <dt className="text-muted-foreground">소속 반</dt>
          <dd>{s.group?.name ?? '없음'}</dd>
          <dt className="text-muted-foreground">{ACADEMY_WORDS.enrolledLessons}</dt>
          <dd>{s.classes.length > 0 ? s.classes.map((c) => c.name).join(', ') : '없음'}</dd>
          <dt className="text-muted-foreground">PIN</dt>
          <dd>{s.pinIssuedAt ? `${dateTime(s.pinIssuedAt)} 발급 (번호는 다시 볼 수 없어요)` : '없음'}</dd>
          {s.purgeAfter && <>
            <dt className="text-muted-foreground">파기 예정</dt>
            <dd>{dayLabel(s.purgeAfter)} 이후</dd>
          </>}
        </dl>
        {active && (
          <div className="flex flex-wrap gap-2">
            <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={() => void reissue()}>PIN 재발급</button>
            <button type="button" disabled={busy} className={buttonStyles.danger} onClick={() => void leave()}>퇴원</button>
          </div>
        )}
        <StudentGuardiansPanel storeId={storeId} studentId={studentId} studentName={s.name} academyName={academyName}
          active={active} />
        <AttendanceNoticesPanel storeId={storeId} source={{ studentId }} canDecide onDecided={onChanged} />
        <section className="flex flex-col gap-2">
          <div className="flex items-center justify-between gap-2">
            <h3 className="text-sm font-semibold">보호자 동의 기록</h3>
            {!withdrawn && (
              <button type="button" disabled={busy} className={buttonStyles.danger} onClick={() => void withdraw()}>동의 철회 기록</button>
            )}
          </div>
          <ul className="flex flex-col gap-1.5 text-sm">
            {newestConsentsFirst(detail.consents).map((c) => (
              <li key={c.consentId} className="rounded-2xl bg-foreground/5 px-3 py-2" data-testid="consent-row">
                <span className="font-medium">{c.kind === 'GRANT' ? '동의' : '철회'}</span>
                {' · '}{c.method === 'PAPER' ? '서면' : '앱'} · 보호자 {c.guardianName ?? '-'} · {dateTime(c.occurredAt)}
                <span className="block text-xs text-muted-foreground">
                  문안 {c.consentVersion}{c.recordedByName && ` · 기록 ${c.recordedByName}`}{c.evidenceNote && ` · ${c.evidenceNote}`}
                </span>
              </li>
            ))}
          </ul>
        </section>
      </div>
    </Section>
  );
}
