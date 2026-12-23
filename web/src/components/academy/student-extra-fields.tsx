import type { ReactNode } from 'react';
import type { Grade, StudentGroup } from '@/api/academy';
import { INPUT } from '@/components/coupon/coupon-shared';
import { ACADEMY_WORDS } from '@/lib/orgTerms';
import { gradeLabel, recommendGrade } from '@/lib/academy';

/**
 * 학생 등록·수정의 선택 항목: 생년월일(원장·실장만 보는 정보)과 소속 반.
 * 생년월일을 넣으면 한국 학제로 추천 학년을 보여 주고, 원장님이 고른 학년과 다르면 "추천대로" 버튼을 낸다
 */
export function StudentExtraFields({ idPrefix, today, birthDate, onBirthDateChange, birthDateBlocked, grade, onApplyGrade,
  groups, groupId, onGroupChange }: {
  idPrefix: string;
  /** "YYYY-MM-DD" (Asia/Seoul) */
  today: string;
  birthDate: string;
  onBirthDateChange: (value: string) => void;
  /** 있으면 생년월일 칸을 막고 이 안내를 대신 보여 준다 (예: 생년월일 항목이 없는 예전 동의서로 동의한 학생) */
  birthDateBlocked?: ReactNode;
  grade: Grade;
  onApplyGrade: (grade: Grade) => void;
  groups: StudentGroup[];
  groupId: number | '';
  onGroupChange: (value: number | '') => void;
}) {
  const recommended = birthDate ? recommendGrade(birthDate, today) : null;
  return (
    <div className="grid gap-3 sm:grid-cols-2">
      <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
        <label htmlFor={`${idPrefix}-birth-date`}>생년월일 (선택)</label>
        <input id={`${idPrefix}-birth-date`} type="date" value={birthDate} max={today} disabled={birthDateBlocked !== undefined}
          onChange={(e) => onBirthDateChange(e.target.value)} className={`${INPUT} text-foreground disabled:opacity-50`} />
        {birthDateBlocked}
        {recommended && (
          <p className="flex flex-wrap items-center gap-2 text-xs font-normal" data-testid="grade-recommendation">
            추천 학년: <strong className="font-medium text-foreground">{gradeLabel(recommended)}</strong>
            {recommended !== grade && (
              <button type="button" onClick={() => onApplyGrade(recommended)} className="text-violet-600 hover:underline">
                추천대로
              </button>
            )}
          </p>
        )}
        {birthDateBlocked === undefined && (
          <p className="text-xs font-normal">원장·실장만 볼 수 있어요. 강사 화면과 태블릿에는 나오지 않아요.</p>
        )}
      </div>
      <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
        <label htmlFor={`${idPrefix}-group`}>{ACADEMY_WORDS.group} (선택)</label>
        <select id={`${idPrefix}-group`} value={groupId}
          onChange={(e) => onGroupChange(e.target.value === '' ? '' : Number(e.target.value))} className={`${INPUT} text-foreground`}>
          <option value="">소속 없음</option>
          {groups.map((g) => <option key={g.groupId} value={g.groupId}>{g.name}</option>)}
        </select>
        <p data-testid="group-help" className="text-xs font-normal">{ACADEMY_WORDS.groupHelp}</p>
      </div>
    </div>
  );
}
