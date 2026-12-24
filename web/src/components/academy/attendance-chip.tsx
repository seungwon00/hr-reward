import type { SessionAttendance } from '@/api/studentAttendance';
import { attendanceLabel, SESSION_STATUS_TONE, TONE_CLASS } from '@/lib/studentAttendance';

// 판정 표시 (보드·달력·보호자 화면 공통)
export function AttendanceChip({ attendance }: {
  attendance: Pick<SessionAttendance, 'status' | 'earlyLeave' | 'missingCheckOut'>;
}) {
  return (
    <span className={`shrink-0 rounded-full px-2.5 py-0.5 text-xs font-medium ${TONE_CLASS[SESSION_STATUS_TONE[attendance.status]]}`}>
      {attendanceLabel(attendance)}
    </span>
  );
}
