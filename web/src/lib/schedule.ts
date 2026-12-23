// 근무 일정 날짜·시각 계산. 서버와 같이 Asia/Seoul 로컬 시각 문자열("2030-01-07", "2030-01-07T22:00:00")만 다룬다.
// 브라우저 타임존 영향을 받지 않도록 날짜 계산은 UTC 기준 Date로만 한다

const SEOUL_DATE = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Seoul', year: 'numeric', month: '2-digit', day: '2-digit',
});

const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토'];

const toUtc = (date: string) => new Date(`${date}T00:00:00Z`);
const fromUtc = (d: Date) => d.toISOString().slice(0, 10);

/** 서울 기준 오늘 날짜 (YYYY-MM-DD) */
export const seoulToday = (now: Date = new Date()) => SEOUL_DATE.format(now);

export function addDays(date: string, days: number): string {
  const d = toUtc(date);
  d.setUTCDate(d.getUTCDate() + days);
  return fromUtc(d);
}

/** date가 속한 주의 월요일 */
export function weekStartOf(date: string): string {
  const day = toUtc(date).getUTCDay(); // 0: 일요일
  return addDays(date, day === 0 ? -6 : 1 - day);
}

export const weekDates = (weekStart: string) => Array.from({ length: 7 }, (_, i) => addDays(weekStart, i));

/** "1/7 (월)" */
export function dayLabel(date: string): string {
  const d = toUtc(date);
  return `${d.getUTCMonth() + 1}/${d.getUTCDate()} (${WEEKDAYS[d.getUTCDay()]})`;
}

/** "12/23" (요일 없이) */
export const monthDayLabel = (date: string) => `${Number(date.slice(5, 7))}/${Number(date.slice(8, 10))}`;

/** 근무는 시작한 날에 속한다 */
export const businessDate = (startAt: string) => startAt.slice(0, 10);

const timeOf = (dateTime: string) => dateTime.slice(11, 16);

/**
 * 근무 날짜와 시작·종료 시각(HH:mm)으로 요청 시각을 만든다.
 * 종료 시각이 시작 시각과 같거나 이르면 다음 날 종료(자정을 넘는 근무)로 본다
 */
export function toShiftRange(date: string, start: string, end: string) {
  const endDate = end <= start ? addDays(date, 1) : date;
  return { startAt: `${date}T${start}:00`, endAt: `${endDate}T${end}:00` };
}

/** "22:00 ~ 익일 06:00" */
export function shiftLabel(startAt: string, endAt: string): string {
  const nextDay = businessDate(endAt) !== businessDate(startAt);
  return `${timeOf(startAt)} ~ ${nextDay ? '익일 ' : ''}${timeOf(endAt)}`;
}

// 로컬 시각 문자열끼리의 차이만 필요하므로 둘 다 UTC로 읽어 타임존 영향 없이 뺀다
const toMinutes = (dateTime: string) => new Date(`${dateTime}Z`).getTime() / 60000;

/** 근무 길이(분): 시작~종료, 휴게시간 포함 */
export const shiftMinutes = (startAt: string, endAt: string) => toMinutes(endAt) - toMinutes(startAt);

/** 실근무 시간 합계(분). 서버가 계산한 workMinutes(근무 길이 - 휴게시간)를 더한다 */
export const totalWorkMinutes = (schedules: { workMinutes: number }[]) =>
  schedules.reduce((sum, s) => sum + s.workMinutes, 0);

/** 근로기준법 제54조: 실근무(근로시간) 4시간 이상이면 30분, 8시간 이상이면 1시간 이상 휴게 */
export function requiredBreakForWork(workMinutes: number): number {
  if (workMinutes >= 8 * 60) return 60;
  if (workMinutes >= 4 * 60) return 30;
  return 0;
}

/**
 * 근무 길이(시작~종료)로 환산한 법정 최소 휴게시간. 폼의 기본값으로 쓴다.
 * - 4시간 미만: 0분 (실근무도 4시간 미만)
 * - 4시간 ~ 8시간 30분 미만: 30분 (30분을 빼면 실근무 8시간 미만)
 * - 8시간 30분 이상: 60분 (30분만 빼면 실근무가 8시간 이상이 된다)
 */
export function legalMinimumBreakMinutes(shiftLength: number): number {
  if (shiftLength >= 8 * 60 + 30) return 60;
  if (shiftLength >= 4 * 60) return 30;
  return 0;
}

/** 입력한 휴게시간이 실근무(근무 길이 - 휴게) 기준 법정 최소보다 짧은지 */
export const isBreakBelowLegalMinimum = (shiftLength: number, breakMinutes: number) =>
  breakMinutes < requiredBreakForWork(shiftLength - breakMinutes);

/** "휴게 1시간", 휴게가 없으면 null */
export const breakLabel = (breakMinutes: number) => (breakMinutes > 0 ? `휴게 ${hoursLabel(breakMinutes)}` : null);

/** "10:00 ~ 18:00 · 휴게 1시간" */
export function scheduleLabel(s: { startAt: string; endAt: string; breakMinutes: number }): string {
  const rest = breakLabel(s.breakMinutes);
  return rest ? `${shiftLabel(s.startAt, s.endAt)} · ${rest}` : shiftLabel(s.startAt, s.endAt);
}

/** 주휴수당 발생 기준: 1주 소정근로시간(휴게시간 제외) 15시간 이상 */
export const WEEKLY_HOLIDAY_ALLOWANCE_MINUTES = 15 * 60;

export const isWeeklyHolidayAllowanceEligible = (weeklyMinutes: number) =>
  weeklyMinutes >= WEEKLY_HOLIDAY_ALLOWANCE_MINUTES;

/** "15시간", "7시간 30분", "30분", "0시간" */
export function hoursLabel(minutes: number): string {
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  if (m === 0) return `${h}시간`;
  return h === 0 ? `${m}분` : `${h}시간 ${m}분`;
}

export const shiftTimes = (startAt: string, endAt: string) => ({ start: timeOf(startAt), end: timeOf(endAt) });
