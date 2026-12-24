import { apiRequest } from '@/api/client';

/** 관공서 공휴일 (매장과 무관). substitute: 대체공휴일 */
export interface Holiday {
  date: string;
  name: string;
  substitute: boolean;
}

export interface HolidayYear {
  year: number;
  /** 공휴일 데이터가 있는 마지막 연도. 표가 비었으면 null. 연간 달력 ▶의 끝 */
  lastDataYear: number | null;
  holidays: Holiday[];
}

export const getHolidays = (year: number) => apiRequest<HolidayYear>(`/api/v1/holidays?year=${year}`);
