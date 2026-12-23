import type { AcademyClass } from '@/api/academy';
import { gradeLabel, timetableSummary } from '@/lib/academy';

// 수업 요약 (이름·담당·시간표·학생). 강사의 담당 수업 화면과 오늘 출석 화면이 함께 쓴다
export function ClassSummary({ academyClass, today, showStudents = true }: {
  academyClass: AcademyClass;
  today: string;
  showStudents?: boolean;
}) {
  const { current, upcoming } = timetableSummary(academyClass.schedules, today);
  return (
    <div className="flex flex-col gap-2 rounded-2xl border border-border p-4" data-testid="class-summary">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <p className="font-semibold">{academyClass.name}</p>
        <p className="text-xs text-muted-foreground">
          {academyClass.teacherName ? `담당 ${academyClass.teacherName}` : '담당 없음'} · 학생 {academyClass.students.length}명
        </p>
      </div>
      <p className="text-sm tabular-nums">{current}</p>
      {upcoming && <p className="text-xs text-amber-700 dark:text-amber-300">{upcoming}</p>}
      {showStudents && academyClass.students.length > 0 && (
        <ul className="flex flex-wrap gap-1.5 text-sm">
          {academyClass.students.map((s) => (
            <li key={s.studentId} className="rounded-full bg-foreground/5 px-2.5 py-0.5">
              {s.name} <span className="text-xs text-muted-foreground">{gradeLabel(s.grade)}</span>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
