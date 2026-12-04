import { describe, expect, it } from 'vitest';
import type { AttendanceSettings } from '@/api/attendance';
import { displayedMode, graceSaveBody, hasUnsavedGrace, modeChangeBody } from '@/lib/attendanceSettings';

const saved: AttendanceSettings = { lateGraceMinutes: 5, earlyLeaveGraceMinutes: 10, correctionMode: 'IMMEDIATE' };

describe('근태 설정', () => {
  it('허용 시간 칸이 저장된 값과 다르면 저장하지 않은 변경', () => {
    expect(hasUnsavedGrace(saved, 5, 10)).toBe(false);
    expect(hasUnsavedGrace(saved, 7, 10)).toBe(true);
    expect(hasUnsavedGrace(saved, 5, 0)).toBe(true);
    // 칸을 비운 것도 변경
    expect(hasUnsavedGrace(saved, null, 10)).toBe(true);
  });

  it('수정 방식을 바꿀 때는 입력 중인 허용 시간이 아니라 저장된 값을 보낸다', () => {
    expect(modeChangeBody(saved, 'APPROVAL'))
      .toEqual({ lateGraceMinutes: 5, earlyLeaveGraceMinutes: 10, correctionMode: 'APPROVAL' });
  });

  it('허용 시간을 저장할 때는 저장된 수정 방식을 유지한다', () => {
    expect(graceSaveBody({ ...saved, correctionMode: 'APPROVAL' }, 15, 20))
      .toEqual({ lateGraceMinutes: 15, earlyLeaveGraceMinutes: 20, correctionMode: 'APPROVAL' });
  });

  it('저장 중에는 누른 값, 끝나면(성공·실패) 저장된 값을 보인다', () => {
    expect(displayedMode(saved, 'APPROVAL')).toBe('APPROVAL');
    // 실패: pending을 비우면 원래 값으로 돌아간다
    expect(displayedMode(saved, null)).toBe('IMMEDIATE');
    // 성공: 저장된 값이 바뀐 뒤 pending을 비운다
    expect(displayedMode({ ...saved, correctionMode: 'APPROVAL' }, null)).toBe('APPROVAL');
  });
});
