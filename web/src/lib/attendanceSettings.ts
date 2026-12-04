import type { AttendanceSettings, CorrectionMode } from '@/api/attendance';

// 근태 설정 패널 계산. 수정 방식은 누르는 즉시 저장하고, 지각·조퇴 허용 시간은 저장 버튼으로 저장한다.
// saved는 서버에 마지막으로 저장된 값이다

/** 지각·조퇴 칸이 저장된 값과 다른지 (칸을 비운 것도 변경) */
export const hasUnsavedGrace = (saved: AttendanceSettings, late: number | null, earlyLeave: number | null) =>
  late !== saved.lateGraceMinutes || earlyLeave !== saved.earlyLeaveGraceMinutes;

/**
 * 수정 방식만 바꿀 때 보낼 값. 지각·조퇴는 저장된 값을 그대로 보낸다
 * (입력 중인 허용 시간이 라디오를 누르는 바람에 같이 저장되지 않게)
 */
export const modeChangeBody = (saved: AttendanceSettings, mode: CorrectionMode): AttendanceSettings => ({
  lateGraceMinutes: saved.lateGraceMinutes,
  earlyLeaveGraceMinutes: saved.earlyLeaveGraceMinutes,
  correctionMode: mode,
});

/** 허용 시간 저장: 입력한 값 + 저장된 수정 방식 */
export const graceSaveBody = (saved: AttendanceSettings, late: number, earlyLeave: number): AttendanceSettings => ({
  lateGraceMinutes: late,
  earlyLeaveGraceMinutes: earlyLeave,
  correctionMode: saved.correctionMode,
});

/** 라디오에 보일 값: 저장 중이면 누른 값, 아니면 저장된 값 (실패하면 pending을 비워 원래 값으로 돌아간다) */
export const displayedMode = (saved: AttendanceSettings, pending: CorrectionMode | null) =>
  pending ?? saved.correctionMode;
