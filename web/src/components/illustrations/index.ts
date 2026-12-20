import type { ComponentType } from 'react';
import { CheckInSuccess } from '@/components/illustrations/check-in-success';
import { CheckOutWave } from '@/components/illustrations/check-out-wave';
import { EmptyCalendar } from '@/components/illustrations/empty-calendar';
import { EmptyCouponBox } from '@/components/illustrations/empty-coupon-box';
import { EmptyReceipt } from '@/components/illustrations/empty-receipt';
import { EmptyRoster } from '@/components/illustrations/empty-roster';
import { EmptyTimetable } from '@/components/illustrations/empty-timetable';
import { EmptyWorkplace } from '@/components/illustrations/empty-workplace';
import type { IllustrationProps } from '@/components/illustrations/illustration';

/** 일러스트 목록 (개발용 미리보기 /dev/illustrations, 테스트). 넣을 위치는 설계 4.2 */
export const ILLUSTRATIONS: { name: string; use: string; Component: ComponentType<IllustrationProps> }[] = [
  { name: 'EmptyCalendar', use: '빈 화면: 근무표·일정', Component: EmptyCalendar },
  { name: 'EmptyRoster', use: '빈 화면: 학생·담당 반', Component: EmptyRoster },
  { name: 'EmptyCouponBox', use: '빈 화면: 쿠폰함', Component: EmptyCouponBox },
  { name: 'EmptyReceipt', use: '빈 화면: 명세서·급여', Component: EmptyReceipt },
  { name: 'EmptyTimetable', use: '빈 화면: 반·수업', Component: EmptyTimetable },
  { name: 'EmptyWorkplace', use: '빈 화면: 내 일터', Component: EmptyWorkplace },
  { name: 'CheckInSuccess', use: '태블릿: 등원 완료 (PR 3d에서 적용)', Component: CheckInSuccess },
  { name: 'CheckOutWave', use: '태블릿: 하원 (PR 3d에서 적용)', Component: CheckOutWave },
];
