import { describe, expect, it } from 'vitest';
import { ApiError } from '@/api/client';
import type { BoardSession, DayPresence, SessionAttendance } from '@/api/studentAttendance';
import {
  attendanceLabel, boardSummary, canSubmitPin, clockOf, kioskErrorView, monthGrid, presenceLabel, pressDigit, sessionSummary,
  shiftMonth,
} from '@/lib/studentAttendance';

const attendance = (over: Partial<SessionAttendance>): SessionAttendance => ({
  status: 'PRESENT', late: false, earlyLeave: false, missingCheckOut: false, checkInAt: null, checkOutAt: null,
  markId: null, markType: null, markMemo: null, ...over,
});

describe('판정 표시', () => {
  it('지각과 조퇴가 함께면 둘 다, 하원 누락은 덧붙인다', () => {
    expect(attendanceLabel(attendance({ status: 'LATE', late: true, earlyLeave: true }))).toBe('지각 · 조퇴');
    expect(attendanceLabel(attendance({ missingCheckOut: true }))).toBe('출석 · 하원 기록 없음');
    expect(attendanceLabel(attendance({ status: 'EXCUSED' }))).toBe('사유 결석');
  });
});

const inAcademy = (at: string): DayPresence => ({ state: 'IN_ACADEMY', checkInAt: at, checkOutAt: null });
const left = (at: string | null): DayPresence => ({ state: 'LEFT', checkInAt: '2027-03-02T14:00:00', checkOutAt: at });
const notYet: DayPresence = { state: 'NOT_YET', checkInAt: null, checkOutAt: null };

describe('보드 요약', () => {
  it('등원·아직 안 옴은 오늘 방문 기준, 미등원은 수업 시작 후 미연결(NOT_ARRIVED)만', () => {
    const session = {
      students: [
        // 00:07 등원, 15:30 수업 전 → 등원으로 센다
        { presence: inAcademy('2027-03-02T00:07:00'), attendance: attendance({ status: 'UPCOMING' }) },
        { presence: inAcademy('2027-03-02T15:10:00'), attendance: attendance({ status: 'IN_CLASS', late: true }) },
        { presence: left('2027-03-02T13:45:00'), attendance: attendance({ status: 'NOT_ARRIVED' }) },
        { presence: notYet, attendance: attendance({ status: 'NOT_ARRIVED' }) },
        { presence: notYet, attendance: attendance({ status: 'EXCUSED' }) },
      ],
    } as BoardSession;
    expect(sessionSummary(session)).toEqual({ arrived: 3, notYet: 2, notArrived: 2, late: 1, absent: 0 });
  });

  it('화면 위쪽 숫자는 학생 한 명을 한 번만 센다 (두 수업을 들어도)', () => {
    const minjun = (status: SessionAttendance['status'], late = false) =>
      ({ studentId: 1, presence: inAcademy('2027-03-02T15:08:00'), attendance: attendance({ status, late }) });
    const seoyeon = { studentId: 2, presence: notYet, attendance: attendance({ status: 'NOT_ARRIVED' }) };
    const sessions = [
      { students: [minjun('LATE', true), seoyeon] },
      { students: [minjun('UPCOMING'), { ...seoyeon, attendance: attendance({ status: 'UPCOMING' }) }] },
    ] as BoardSession[];

    expect(boardSummary(sessions)).toEqual({ arrived: 1, notYet: 1, present: 0, late: 1, absent: 0, notArrived: 1 });
    expect(boardSummary([])).toEqual({ arrived: 0, notYet: 0, present: 0, late: 0, absent: 0, notArrived: 0 });
  });

  it('등원(학원 방문)과 수업 결과는 기준이 다르다: 수업이 끝난 뒤 등원한 학생은 등원 1 + 결석 1', () => {
    const sessions = [{
      students: [
        // 15:00~16:00 수업이 끝난 뒤 16:30 등원 → 학원에는 왔지만 수업은 결석
        { studentId: 1, presence: inAcademy('2027-03-02T16:30:00'), attendance: attendance({ status: 'ABSENT' }) },
        { studentId: 2, presence: left('2027-03-02T16:05:00'), attendance: attendance({ status: 'PRESENT' }) },
        { studentId: 3, presence: inAcademy('2027-03-02T15:20:00'), attendance: attendance({ status: 'IN_CLASS', late: true }) },
        { studentId: 4, presence: notYet, attendance: attendance({ status: 'NOT_ARRIVED' }) },
        { studentId: 5, presence: notYet, attendance: attendance({ status: 'EXCUSED' }) },
      ],
    }] as BoardSession[];

    expect(boardSummary(sessions)).toEqual({ arrived: 3, notYet: 2, present: 1, late: 1, absent: 1, notArrived: 1 });
    expect(boardSummary([sessions[0].students[0]].map((s) => ({ students: [s] })) as BoardSession[]))
      .toMatchObject({ arrived: 1, absent: 1 });
  });

  it('지금 상태 문구', () => {
    expect(presenceLabel(inAcademy('2027-03-02T00:07:00'))).toBe('학원에 있음 00:07');
    expect(presenceLabel(left('2027-03-02T17:05:00'))).toBe('하원함 17:05');
    expect(presenceLabel(left(null))).toBe('하원함 (하원 기록 없음)');
    expect(presenceLabel(notYet)).toBe('아직 안 옴');
  });
});

describe('달력', () => {
  it('앞뒤 달 (해 넘김 포함)', () => {
    expect(shiftMonth('2027-03', -1)).toBe('2027-02');
    expect(shiftMonth('2027-12', 1)).toBe('2028-01');
    expect(shiftMonth('2027-01', -1)).toBe('2026-12');
  });

  it('월요일 시작, 그달이 아닌 칸은 비운다', () => {
    // 2027-03-01은 월요일, 31일까지
    const weeks = monthGrid('2027-03');
    expect(weeks[0][0]).toBe('2027-03-01');
    expect(weeks.flat().filter(Boolean)).toHaveLength(31);
    expect(weeks.every((w) => w.length === 7)).toBe(true);
    // 2026-11-01은 일요일 → 앞에 6칸
    expect(monthGrid('2026-11')[0].slice(0, 7)).toEqual([null, null, null, null, null, null, '2026-11-01']);
  });

  it('시각만', () => {
    expect(clockOf('2027-03-02T15:08:00')).toBe('15:08');
    expect(clockOf(null)).toBe('');
  });
});

describe('태블릿 키패드', () => {
  it('6자리까지 받고 4자리·6자리일 때만 확인', () => {
    let pin = '';
    for (const d of '1234567') pin = pressDigit(pin, d);
    expect(pin).toBe('123456');
    expect(canSubmitPin('123')).toBe(false);
    expect(canSubmitPin('1234')).toBe(true);
    expect(canSubmitPin('12345')).toBe(false);
    expect(canSubmitPin('123456')).toBe(true);
  });

  it('오류에 따라 화면이 바뀐다', () => {
    expect(kioskErrorView(new ApiError(401, 'D002', '끊김'))).toEqual({ kind: 'disconnected' });
    expect(kioskErrorView(new ApiError(423, 'D003', '잠김'))).toEqual({ kind: 'locked' });
    expect(kioskErrorView(new ApiError(0, 'NETWORK_ERROR', '연결 안 됨'))).toEqual({ kind: 'offline' });
    expect(kioskErrorView(new ApiError(429, 'C008', '많음', [], 42)))
      .toEqual({ kind: 'keypad', message: '잠시 후 다시 눌러 주세요 (42초)', tone: 'error' });
    expect(kioskErrorView(new ApiError(400, 'D005', '번호를 다시 확인해 주세요.')))
      .toEqual({ kind: 'keypad', message: '번호를 다시 확인해 주세요.', tone: 'error' });
    // "방금 등원했어요"는 오류가 아니라 안내
    expect(kioskErrorView(new ApiError(409, 'D007', '방금 등원했어요.')))
      .toEqual({ kind: 'keypad', message: '방금 등원했어요.', tone: 'info' });
    expect(kioskErrorView(new Error('?'))).toEqual({ kind: 'offline' });
  });
});
