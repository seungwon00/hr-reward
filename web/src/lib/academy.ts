import type { AcademyClass, ClassSchedule, ClassSlotInput, Grade, StudentStatus } from '@/api/academy';
import { DAY_MINUTES, minutesOf, type TimeBlock } from '@/lib/calendarLayout';

// 학원 화면 계산 (학년·요일 이름, 오늘 수업, 시간표 요약, 시간표 입력 검사)

// 유치부 5·6·7세는 학원 관례인 한국식 나이 (설계 academy.md 15.1)
export const GRADES: { value: Grade; label: string }[] = [
  { value: 'KINDER_5', label: '5세' }, { value: 'KINDER_6', label: '6세' }, { value: 'KINDER_7', label: '7세' },
  { value: 'E1', label: '초1' }, { value: 'E2', label: '초2' }, { value: 'E3', label: '초3' },
  { value: 'E4', label: '초4' }, { value: 'E5', label: '초5' }, { value: 'E6', label: '초6' },
  { value: 'M1', label: '중1' }, { value: 'M2', label: '중2' }, { value: 'M3', label: '중3' },
  { value: 'H1', label: '고1' }, { value: 'H2', label: '고2' }, { value: 'H3', label: '고3' },
  { value: 'ETC', label: '기타' },
];

export const gradeLabel = (grade: Grade) => GRADES.find((g) => g.value === grade)?.label ?? grade;

const SCHOOL_GRADES: Grade[] = ['E1', 'E2', 'E3', 'E4', 'E5', 'E6', 'M1', 'M2', 'M3', 'H1', 'H2', 'H3'];
const KINDER_GRADES: Record<number, Grade> = { 5: 'KINDER_5', 6: 'KINDER_6', 7: 'KINDER_7' };

/**
 * 생년월일로 학년 추천 (한국 학제, 원장님이 바꿀 수 있다). 학년도는 3월 1일 시작(1~2월은 전 학년도).
 * 초등 학년 = 학년도 − 출생연도 − 6: 1~6 초, 7~9 중, 10~12 고, 13 이상 기타.
 * 초1보다 어리면 한국식 나이(학년도 − 출생연도 + 1) 5·6·7세 → 유치부, 4세 이하는 추천 없음(null)
 * @param birthDate "YYYY-MM-DD"
 * @param today "YYYY-MM-DD" (Asia/Seoul)
 */
export function recommendGrade(birthDate: string, today: string): Grade | null {
  const birthYear = Number(birthDate.slice(0, 4));
  const year = Number(today.slice(0, 4));
  if (!birthYear || !year || birthDate >= today) return null;
  const schoolYear = Number(today.slice(5, 7)) >= 3 ? year : year - 1;
  const schoolGrade = schoolYear - birthYear - 6;
  if (schoolGrade >= 13) return 'ETC';
  if (schoolGrade >= 1) return SCHOOL_GRADES[schoolGrade - 1];
  return KINDER_GRADES[schoolYear - birthYear + 1] ?? null;
}

/** "2019년생 · 만 7세" (만 나이는 서버가 오늘 기준으로 계산한 값) */
export function birthLabel(birthDate: string, age: number | null): string {
  const year = `${birthDate.slice(0, 4)}년생`;
  return age === null ? year : `${year} · 만 ${age}세`;
}

export const STUDENT_STATUS_LABEL: Record<StudentStatus, string> = {
  PENDING_CONSENT: '동의 대기',
  ACTIVE: '수강 중',
  LEFT: '퇴원',
  CONSENT_WITHDRAWN: '동의 철회',
};

/** 1 = 월 ... 7 = 일 (서버와 같은 ISO 요일) */
export const WEEKDAYS = ['월', '화', '수', '목', '금', '토', '일'] as const;
export const weekdayLabel = (dayOfWeek: number) => WEEKDAYS[dayOfWeek - 1] ?? '?';

/** "YYYY-MM-DD"의 ISO 요일 (1 = 월 ... 7 = 일) */
export function isoDayOf(date: string): number {
  const day = new Date(`${date}T00:00:00Z`).getUTCDay();
  return day === 0 ? 7 : day;
}

export const hhmm = (time: string) => time.slice(0, 5);

const isValidOn = (s: ClassSchedule, date: string) => s.validFrom <= date && (s.validTo === null || s.validTo >= date);

/** 그날 수업 (요일·유효 기간이 맞는 시간표), 시작 시각 순 */
export function schedulesOn(schedules: ClassSchedule[], date: string): ClassSchedule[] {
  const day = isoDayOf(date);
  return schedules
    .filter((s) => s.dayOfWeek === day && isValidOn(s, date))
    .sort((a, b) => a.startTime.localeCompare(b.startTime));
}

/** 오늘 수업이 있는 반과 그 시간 (휴원·휴강은 아직 반영하지 않는다) */
export function todaysClasses(classes: AcademyClass[], date: string) {
  return classes
    .flatMap((c) => schedulesOn(c.schedules, date).map((s) => ({ academyClass: c, schedule: s })))
    .sort((a, b) => a.schedule.startTime.localeCompare(b.schedule.startTime));
}

/**
 * 지금 유효한 시간표 요약: "월·수 15:00–16:30, 금 17:00–18:00". 같은 시간이면 요일을 묶는다.
 * 앞으로 바뀔 예정이면 별도로 알려 준다
 */
export function timetableSummary(schedules: ClassSchedule[], today: string): { current: string; upcoming: string | null } {
  const current = schedules.filter((s) => isValidOn(s, today));
  const future = schedules.filter((s) => s.validFrom > today);
  const summarize = (rows: ClassSchedule[]) => {
    const byTime = new Map<string, number[]>();
    for (const s of [...rows].sort((a, b) => a.dayOfWeek - b.dayOfWeek)) {
      const key = `${hhmm(s.startTime)}–${hhmm(s.endTime)}`;
      byTime.set(key, [...(byTime.get(key) ?? []), s.dayOfWeek]);
    }
    return [...byTime.entries()].map(([time, days]) => `${days.map(weekdayLabel).join('·')} ${time}`).join(', ');
  };
  const nextStart = future.map((s) => s.validFrom).sort()[0];
  return {
    current: current.length > 0 ? summarize(current) : '시간표 없음',
    upcoming: nextStart ? `${nextStart}부터 ${summarize(future.filter((s) => s.validFrom === nextStart)) || '수업 없음'}` : null,
  };
}

/** 운영 중인 반의 지금 시간표로 한 주에 열리는 수업 수 (반·시간표 화면 위쪽 숫자) */
export const weeklySessionCount = (classes: AcademyClass[], today: string) =>
  classes.filter((c) => c.active).reduce((sum, c) => sum + c.schedules.filter((s) => isValidOn(s, today)).length, 0);

/** 시간표 입력 검사 (최종 판단은 서버). 문제가 없으면 null */
export function slotsError(slots: ClassSlotInput[]): string | null {
  if (slots.some((s) => !s.startTime || !s.endTime)) return '시작·종료 시각을 모두 입력해 주세요.';
  if (slots.some((s) => s.endTime <= s.startTime)) return '종료 시각은 시작 시각보다 늦어야 해요.';
  for (let day = 1; day <= 7; day++) {
    const sorted = slots.filter((s) => s.dayOfWeek === day).sort((a, b) => a.startTime.localeCompare(b.startTime));
    for (let i = 1; i < sorted.length; i++) {
      if (sorted[i].startTime < sorted[i - 1].endTime) return `${weekdayLabel(day)}요일 수업 시간이 겹쳐요.`;
    }
  }
  return null;
}

/** 지금 유효한 시간표를 편집 칸으로 (편집 시작값) */
export const slotsFromSchedules = (schedules: ClassSchedule[], today: string): ClassSlotInput[] =>
  schedules.filter((s) => isValidOn(s, today))
    .sort((a, b) => a.dayOfWeek - b.dayOfWeek || a.startTime.localeCompare(b.startTime))
    .map((s) => ({ dayOfWeek: s.dayOfWeek, startTime: hhmm(s.startTime), endTime: hhmm(s.endTime) }));

/** 보유 기간 문구: 365 → "1년", 730 → "2년", 그 밖은 "N일" */
export const retentionLabel = (days: number) => (days % 365 === 0 ? `${days / 365}년` : `${days}일`);

/** 보호자 동의 기록: 최신순 (같은 시각이면 나중에 기록한 것 먼저) */
export const newestConsentsFirst = <T extends { consentId: number; occurredAt: string }>(consents: T[]): T[] =>
  [...consents].sort((a, b) => b.occurredAt.localeCompare(a.occurredAt) || b.consentId - a.consentId);

/** 시간표 블록 하나: 그 주 그 날짜에 열리는 수업 (요일·유효 기간이 맞는 시간표) */
export interface LessonBlock extends TimeBlock {
  academyClass: AcademyClass;
  schedule: ClassSchedule;
  date: string;
  /** 수업별 색 번호 (같은 수업은 늘 같은 색. 색만으로 구분하지 않도록 이름을 함께 쓴다) */
  tone: number;
}

/** 강사 필터: null = 전체, 'none' = 담당 없음, 숫자 = 그 강사(memberId) */
export type TeacherFilter = number | 'none' | null;

export const LESSON_TONES = 6;

/**
 * 주간 시간표 블록: 운영 중인 수업의 dates(월~일) 날짜별 시간표. 열은 날짜, 시각은 분.
 * 끝 시각이 시작보다 이르면(자정을 넘김) 그날 24시까지로 자른다
 */
export function lessonBlocks(classes: AcademyClass[], dates: string[], teacher: TeacherFilter = null): LessonBlock[] {
  const active = classes.filter((c) => c.active);
  const toneOf = new Map(active.map((c, i) => [c.classId, i % LESSON_TONES]));
  return active
    .filter((c) => teacher === null || (teacher === 'none' ? c.teacherMemberId === null : c.teacherMemberId === teacher))
    .flatMap((c) => dates.flatMap((date) => schedulesOn(c.schedules, date).map((s) => {
      const startMin = minutesOf(s.startTime);
      const end = minutesOf(s.endTime);
      return {
        id: `${c.classId}-${s.scheduleId}-${date}`, columnKey: date, startMin, endMin: end > startMin ? end : DAY_MINUTES,
        academyClass: c, schedule: s, date, tone: toneOf.get(c.classId) ?? 0,
      };
    })))
    .sort((a, b) => a.date.localeCompare(b.date) || a.startMin - b.startMin);
}

/** 강사 필터 선택지: 수업을 맡은 강사(이름 순) + 담당 없는 수업이 있으면 "담당 없음" */
export function teacherOptions(classes: AcademyClass[]): { value: TeacherFilter; label: string }[] {
  const active = classes.filter((c) => c.active);
  const teachers = new Map<number, string>();
  for (const c of active) if (c.teacherMemberId !== null) teachers.set(c.teacherMemberId, c.teacherName ?? '강사');
  return [
    ...[...teachers.entries()].sort((a, b) => a[1].localeCompare(b[1])).map(([id, name]) => ({ value: id, label: name })),
    ...(active.some((c) => c.teacherMemberId === null) ? [{ value: 'none' as const, label: '담당 없음' }] : []),
  ];
}
