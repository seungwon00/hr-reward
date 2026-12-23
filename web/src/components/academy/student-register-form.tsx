import React, { useState } from 'react';
import { Link } from 'react-router';
import { registerStudent, type AcademyClass, type Grade, type StudentGroup, type StudentPin } from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import { StudentExtraFields } from '@/components/academy/student-extra-fields';
import { INPUT } from '@/components/coupon/coupon-shared';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { Section } from '@/components/ui/section';
import { ACADEMY_WORDS } from '@/lib/orgTerms';
import { GRADES, recommendGrade } from '@/lib/academy';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

const INITIAL_GRADE: Grade = 'E1';

/**
 * 학생 등록 = 보호자 서면 동의 기록과 함께 (설계 8.3). "서면 동의서를 받았습니다" 확인이 있어야 등록되고,
 * 등록되면 바로 PIN이 발급된다
 */
export function StudentRegisterForm({ storeId, classes, groups, today, onRegistered, onCancel }: {
  storeId: number;
  classes: AcademyClass[];
  groups: StudentGroup[];
  /** "YYYY-MM-DD" (Asia/Seoul) — 학년 추천 기준 */
  today: string;
  onRegistered: (issued: StudentPin) => void;
  /** 있으면 "취소" 버튼 (학생 화면의 펼친 등록 폼 닫기) */
  onCancel?: () => void;
}) {
  const handleError = useApiErrorHandler();
  const [name, setName] = useState('');
  const [grade, setGrade] = useState<Grade>(INITIAL_GRADE);
  // 원장님이 학년을 직접 고르기 전에는 생년월일로 추천 학년을 바로 넣는다
  const [gradeTouched, setGradeTouched] = useState(false);
  const [birthDate, setBirthDate] = useState('');
  const [groupId, setGroupId] = useState<number | ''>('');
  const [classIds, setClassIds] = useState<number[]>([]);
  const [guardianName, setGuardianName] = useState('');
  const [evidenceNote, setEvidenceNote] = useState('');
  const [received, setReceived] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);

  const ready = name.trim() !== '' && guardianName.trim() !== '' && received;

  const submit = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!ready || busy) return;
    setBusy(true);
    setError(null);
    try {
      const issued = await registerStudent(storeId, {
        name: name.trim(), grade, birthDate: birthDate || null, groupId: groupId === '' ? null : groupId, classIds,
        consent: { received, guardianName: guardianName.trim(), ...(evidenceNote.trim() && { evidenceNote: evidenceNote.trim() }) },
      });
      // 등록하면 학년까지 모두 처음 값으로
      setName('');
      setGrade(INITIAL_GRADE);
      setGradeTouched(false);
      setBirthDate('');
      setGroupId('');
      setClassIds([]);
      setGuardianName('');
      setEvidenceNote('');
      setReceived(false);
      onRegistered(issued);
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  const changeBirthDate = (value: string) => {
    setBirthDate(value);
    const recommended = value ? recommendGrade(value, today) : null;
    if (recommended && !gradeTouched) setGrade(recommended);
  };

  const toggleClass = (id: number) =>
    setClassIds((ids) => (ids.includes(id) ? ids.filter((x) => x !== id) : [...ids, id]));

  return (
    <Section title="학생 등록" description="보호자 서면 동의를 기록하면 바로 출석 PIN이 발급돼요.">
      <form className="flex flex-col gap-4" onSubmit={submit} data-testid="student-register-form">
        <FormError message={error?.message} details={error?.details} />
        <div className="grid gap-3 sm:grid-cols-[1fr_auto]">
          <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
            <label htmlFor="register-name">학생 이름</label>
            <input id="register-name" value={name} onChange={(e) => setName(e.target.value)} maxLength={50} required className={`${INPUT} text-foreground`} />
          </div>
          <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
            <label htmlFor="register-grade">학년</label>
            <select id="register-grade" value={grade} onChange={(e) => {
              setGrade(e.target.value as Grade);
              setGradeTouched(true);
            }} className={`${INPUT} text-foreground`}>
              {GRADES.map((g) => <option key={g.value} value={g.value}>{g.label}</option>)}
            </select>
          </div>
        </div>
        <StudentExtraFields idPrefix="register" today={today} birthDate={birthDate} onBirthDateChange={changeBirthDate}
          grade={grade} onApplyGrade={setGrade} groups={groups} groupId={groupId} onGroupChange={setGroupId} />
        {classes.length > 0 && (
          <fieldset className="flex flex-col gap-2">
            <legend className="mb-1 text-sm font-medium text-muted-foreground">{ACADEMY_WORDS.enrolledLessons} (선택)</legend>
            <p data-testid="lesson-help" className="text-xs text-muted-foreground">{ACADEMY_WORDS.lessonHelp}</p>
            <div className="flex flex-wrap gap-2">
              {classes.map((c) => (
                <label key={c.classId} htmlFor={`register-class-${c.classId}`}
                  className="flex cursor-pointer items-center gap-2 rounded-2xl border border-border px-3 py-1.5 text-sm">
                  <input id={`register-class-${c.classId}`} type="checkbox" checked={classIds.includes(c.classId)}
                    onChange={() => toggleClass(c.classId)} className="accent-violet-600" />
                  {c.name}
                </label>
              ))}
            </div>
          </fieldset>
        )}
        <fieldset className="flex flex-col gap-3 rounded-2xl bg-foreground/5 p-4">
          <legend className="sr-only">보호자 동의</legend>
          <p className="text-sm font-medium">보호자 동의 <span className="font-normal text-muted-foreground">
            · <Link to={`/stores/${storeId}/consent-form`} target="_blank" className="text-violet-600 hover:underline">동의서 인쇄</Link>
          </span></p>
          <div className="grid gap-3 sm:grid-cols-2">
            <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
              <label htmlFor="register-guardian-name">동의한 보호자 이름</label>
              <input id="register-guardian-name" value={guardianName} onChange={(e) => setGuardianName(e.target.value)} maxLength={50} required
                className={`${INPUT} bg-background text-foreground`} />
            </div>
            <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
              <label htmlFor="register-evidence-note">동의서 보관 위치 (선택)</label>
              <input id="register-evidence-note" value={evidenceNote} onChange={(e) => setEvidenceNote(e.target.value)} maxLength={200}
                placeholder="예: 3월 수강신청서 철" className={`${INPUT} bg-background text-foreground`} />
            </div>
          </div>
          <label htmlFor="consent-received" className="flex cursor-pointer items-start gap-2 text-sm">
            <input id="consent-received" type="checkbox" checked={received} onChange={(e) => setReceived(e.target.checked)}
              className="mt-0.5 accent-violet-600" />
            <span>보호자에게 <strong className="font-medium">서면 동의서</strong>를 받았습니다 (필수). 동의가 기록되면 바로 출석 PIN이 발급돼요.</span>
          </label>
        </fieldset>
        <div className="flex justify-end gap-2">
          {onCancel && <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={onCancel}>취소</button>}
          <button type="submit" disabled={!ready || busy} className={buttonStyles.primarySmall}>
            {busy ? '등록 중...' : '등록하고 PIN 발급'}
          </button>
        </div>
      </form>
    </Section>
  );
}
