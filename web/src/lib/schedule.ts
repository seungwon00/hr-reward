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

export const shiftTimes = (startAt: string, endAt: string) => ({ start: timeOf(startAt), end: timeOf(endAt) });
