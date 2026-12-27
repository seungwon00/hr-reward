import { describe, expect, it } from 'vitest';
import type { KioskPairingCode } from '@/api/kiosk';
import type { NextItem } from '@/api/studentPoints';
import type { TodayBoard } from '@/api/studentAttendance';
import { PairingCodeNotice } from '@/components/academy/kiosk-devices-panel';
import { TodayBoardView } from '@/components/academy/today-board';
import { boardGroups, filterBoardByGroup } from '@/lib/studentAttendance';
import { KioskConfirm, KioskKeypad, KioskPairing, KioskResult } from '@/pages/KioskPage';
import { labelFor, markup, textOf } from '@/test/markup';

const noop = () => {};

describe('태블릿 화면', () => {
  it('키패드: 0~9, 지우기, 4자리 전에는 확인을 누를 수 없다', () => {
    const html = markup(<KioskKeypad pin="12" busy={false} onDigit={noop} onBackspace={noop} onSubmit={noop} />);
    const text = textOf(html);
    for (const d of '0123456789') expect(text).toContain(d);
    expect(html).toContain('aria-label="지우기"');
    expect(html).toMatch(/<button[^>]*disabled=""[^>]*>확인<\/button>/);
    expect(text).toContain('출석 번호를 눌러 주세요');
  });

  it('키패드 안내 문구: 번호 틀림은 오류 색, "방금 등원했어요"는 안내 색', () => {
    const error = markup(<KioskKeypad pin="" message="번호를 다시 확인해 주세요." busy={false} onDigit={noop} onBackspace={noop} onSubmit={noop} />);
    expect(error).toMatch(/role="alert" class="[^"]*text-destructive[^"]*">번호를 다시 확인해 주세요\.</);
    const info = markup(<KioskKeypad pin="" message="방금 등원했어요." tone="info" busy={false} onDigit={noop} onBackspace={noop} onSubmit={noop} />);
    expect(info).toMatch(/role="status" class="[^"]*text-violet-600[^"]*">방금 등원했어요\.</);
    expect(info).not.toContain('text-destructive');
  });

  it('이름 확인: "김민준 등원할까요?" 맞아요 / 아니에요', () => {
    const text = textOf(markup(<KioskConfirm busy={false} onAnswer={noop}
      lookup={{ confirmId: 'x', studentName: '김민준', action: 'CHECK_IN', expiresInSeconds: 30 }} />));
    expect(text).toContain('김민준 등원할까요?');
    expect(text).toContain('맞아요');
    expect(text).toContain('아니에요');
  });

  it('결과: 포인트를 숨긴 학원은 이름과 하원 시각만', () => {
    const text = textOf(markup(<KioskResult result={{ studentName: '김민준', action: 'CHECK_OUT', at: '2027-03-02T17:05:00', points: null }} />));
    expect(text).toContain('잘 가요!');
    expect(text).toContain('김민준');
    expect(text).toContain('하원 17:05');
    expect(text).not.toContain('포인트');
  });

  const snackRule = { ruleName: '간식', iconKey: null, remaining: 3, points: 10 };
  const nextItem = (over: Partial<NextItem> = {}): NextItem => ({
    itemName: '간식 1개', iconKey: 'SNACK', price: 140, pointsLeft: 20, attendancesLeft: 2, ...over,
  });

  it('결과: 받은 포인트·총 포인트·다음 목표 교환 상품까지 크게, 축하 효과', () => {
    const html = markup(<KioskResult result={{
      studentName: '김민준', action: 'CHECK_IN', at: '2027-03-02T15:00:00',
      points: { earned: 10, balance: 120, nextReward: snackRule, nextItem: nextItem() },
    }} />);
    const text = textOf(html);
    expect(text).toContain('+10점!');
    expect(text).toContain('내 포인트 120점');
    expect(text).toContain('간식 1개까지 20점 남았어요 (출석 약 2번)');
    // 규칙 이름("간식")을 보상처럼 보여 주지 않는다
    expect(text).not.toContain('간식까지');
    expect(html).toContain('🎉');
    expect(html).toContain('motion-reduce:hidden');
  });

  it('결과: 이미 바꿀 수 있는 상품이 있으면 "…로 바꿀 수 있어요!"', () => {
    const text = textOf(markup(<KioskResult result={{
      studentName: '김민준', action: 'CHECK_IN', at: '2027-03-02T15:00:00',
      points: { earned: 10, balance: 150, nextReward: snackRule, nextItem: nextItem({ pointsLeft: 0, attendancesLeft: null }) },
    }} />));
    expect(text).toContain('간식 1개로 바꿀 수 있어요!');
  });

  it('결과: 출석 횟수로 환산 못 하면 점수만', () => {
    const text = textOf(markup(<KioskResult result={{
      studentName: '김민준', action: 'CHECK_IN', at: '2027-03-02T15:00:00',
      points: { earned: 0, balance: 120, nextReward: null, nextItem: nextItem({ attendancesLeft: null }) },
    }} />));
    expect(text).toContain('간식 1개까지 20점 남았어요');
    expect(text).not.toContain('출석 약');
  });

  it('결과: 교환 상품이 하나도 없으면 규칙 기준 (규칙 이름 대신 받는 포인트)', () => {
    const text = textOf(markup(<KioskResult result={{
      studentName: '김민준', action: 'CHECK_IN', at: '2027-03-02T15:00:00',
      points: { earned: 0, balance: 120, nextReward: snackRule, nextItem: null },
    }} />));
    expect(text).toContain('+10점까지 3번 남았어요');
    expect(text).not.toContain('간식');
  });

  it('결과: 이번에 받은 포인트가 없으면 총 포인트와 남은 횟수만 (축하 효과 없음)', () => {
    const html = markup(<KioskResult result={{
      studentName: '김민준', action: 'CHECK_IN', at: '2027-03-02T15:00:00',
      points: { earned: 0, balance: 120, nextReward: null, nextItem: null },
    }} />);
    expect(textOf(html)).not.toContain('점!');
    expect(textOf(html)).toContain('내 포인트 120점');
    expect(html).not.toContain('🎉');
  });

  it('결과 그림: 등원은 체크, 하원은 손 흔들기. 의미 있는 그림이라 role="img" + 이름, 글자도 함께', () => {
    const checkIn = markup(<KioskResult result={{ studentName: '김민준', action: 'CHECK_IN', at: '2027-03-02T15:00:00', points: null }} />);
    expect(checkIn).toMatch(/<svg[^>]*role="img"[^>]*aria-label="등원 완료"/);
    expect(textOf(checkIn)).toContain('등원 15:00');
    const checkOut = markup(<KioskResult result={{ studentName: '김민준', action: 'CHECK_OUT', at: '2027-03-02T17:05:00', points: null }} />);
    expect(checkOut).toMatch(/<svg[^>]*role="img"[^>]*aria-label="하원 완료"/);
  });

  it('결과 애니메이션: 모두 300ms 이하, motion-safe에서만, 축하 효과는 한 번만', () => {
    const html = markup(<KioskResult result={{
      studentName: '김민준', action: 'CHECK_IN', at: '2027-03-02T15:00:00',
      points: { earned: 10, balance: 120, nextReward: { ...snackRule, iconKey: 'SNACK' }, nextItem: null },
    }} />);
    const durations = [...html.matchAll(/duration-(\d+)/g)].map((m) => Number(m[1]));
    expect(durations.length).toBeGreaterThan(0);
    expect(durations.every((d) => d <= 300)).toBe(true);
    expect(html).not.toMatch(/(?<!motion-safe:)\banimate-(in|bounce)\b/);
    expect(html).toContain('animation-duration:300ms');
    expect(html).toContain('animation-iteration-count:1');
    // 아이콘은 장식 (글자가 뜻을 전함)
    expect(textOf(html)).toContain('+10점까지 3번 남았어요');
  });

  it('연결 화면: 연결 코드 입력칸에 라벨이 붙어 있다', () => {
    const html = markup(<KioskPairing busy={false} onPair={noop} />);
    expect(labelFor(html, 'kiosk-pairing-code')).toBe('연결 코드');
  });
});

describe('오늘 출석 보드', () => {
  const board: TodayBoard = {
    date: '2027-03-02',
    sessions: [{
      scheduleId: 1, classId: 1, className: '수학', teacherName: '박강사', startTime: '15:00:00', endTime: '16:00:00',
      students: [
        { studentId: 1, name: '김민준', grade: 'E3', groupId: 10, groupName: '초등부',
          presence: { state: 'IN_ACADEMY', checkInAt: '2027-03-02T15:08:00', checkOutAt: null }, attendance: {
          status: 'LATE', late: true, earlyLeave: false, missingCheckOut: false, checkInAt: '2027-03-02T15:08:00',
          checkOutAt: null, markId: null, markType: null, markMemo: null } },
        { studentId: 3, name: '박지호', grade: 'E3', groupId: null, groupName: null,
          presence: { state: 'IN_ACADEMY', checkInAt: '2027-03-02T00:07:00', checkOutAt: null }, attendance: {
          status: 'UPCOMING', late: false, earlyLeave: false, missingCheckOut: false, checkInAt: null,
          checkOutAt: null, markId: null, markType: null, markMemo: null } },
        { studentId: 2, name: '이서연', grade: 'E4', groupId: 11, groupName: '중등부',
          presence: { state: 'NOT_YET', checkInAt: null, checkOutAt: null }, attendance: {
          status: 'NOT_ARRIVED', late: false, earlyLeave: false, missingCheckOut: false, checkInAt: null,
          checkOutAt: null, markId: null, markType: null, markMemo: null } },
      ],
    }],
  };

  it('반·시간·강사, 등원/아직 안 옴/미등원/지각 수, 학생별 지금 상태와 수업 판정', () => {
    const text = textOf(markup(<TodayBoardView board={board} />));
    expect(text).toContain('수학');
    expect(text).toContain('15:00–16:00 · 박강사');
    expect(text).toContain('등원 2');
    expect(text).toContain('아직 안 옴 1');
    expect(text).toContain('미등원 1');
    expect(text).toContain('지각 1');
    expect(text).toContain('김민준초3초등부학원에 있음 15:08지각');
    // 수업 시작 60분보다 일찍 와도 학원에 있음 + 수업 전 배지
    expect(text).toContain('박지호초3학원에 있음 00:07수업 전');
    expect(text).toContain('이서연초4중등부아직 안 옴미등원');
  });

  it('소속 반: 학생마다 이름 칩, 보드에 나온 소속 반으로 거르는 선택 칸', () => {
    const html = markup(<TodayBoardView board={board} />);
    expect(labelFor(html, 'board-group-filter')).toBe('소속 반');
    expect([...html.matchAll(/<option value="\d*"[^>]*>([^<]*)<\/option>/g)].map((m) => m[1])).toEqual(['전체', '중등부', '초등부']);
    expect([...html.matchAll(/data-testid="board-group">([^<]*)</g)].map((m) => m[1])).toEqual(['초등부', '중등부']);
  });

  it('소속 반 거르기: 그 반 학생만, 학생이 없는 수업은 빠진다', () => {
    expect(boardGroups(board.sessions)).toEqual([{ groupId: 11, name: '중등부' }, { groupId: 10, name: '초등부' }]);
    expect(filterBoardByGroup(board.sessions, null)).toBe(board.sessions);
    expect(filterBoardByGroup(board.sessions, 10)[0].students.map((s) => s.name)).toEqual(['김민준']);
    expect(filterBoardByGroup(board.sessions, 99)).toEqual([]);
  });

  it('위쪽 숫자 요약 (학생 단위): 학원에 온 학생(태블릿 등원 기준)과 수업 결과(시작한 수업 기준)를 따로', () => {
    const html = markup(<TodayBoardView board={board} />);
    expect(html).toContain('aria-label="학원에 온 학생"');
    expect(html).toContain('aria-label="수업 결과"');
    const stats = textOf(/data-testid="board-stats">(.*?)<\/dl><\/div><\/div>/s.exec(html)![1]);
    expect(stats).toContain('학원에 온 학생 · 태블릿 등원 기준등원2명오늘 안 옴1명');
    expect(stats).toContain('수업 결과 · 시작한 수업 기준출석0명지각1명결석0명아직 안 옴1명');
  });

  it('수업이 끝난 뒤 등원한 학생은 등원 1 + 결석 1', () => {
    const late: TodayBoard = { date: '2027-03-02', sessions: [{ ...board.sessions[0], students: [{
      ...board.sessions[0].students[0],
      presence: { state: 'IN_ACADEMY', checkInAt: '2027-03-02T16:30:00', checkOutAt: null },
      attendance: { ...board.sessions[0].students[0].attendance, status: 'ABSENT', late: false, checkInAt: null },
    }] }] };
    const html = markup(<TodayBoardView board={late} />);
    expect(textOf(html)).toContain('등원1명오늘 안 옴0명');
    expect(textOf(html)).toContain('출석0명지각0명결석1명아직 안 옴0명');
    // 수업 줄의 요약 칩에도 결석
    expect(textOf(html)).toContain('결석 1');
  });

  it('수업이 없는 날: 일러스트 + 안내 + 다음 행동', () => {
    const html = markup(<TodayBoardView board={{ date: '2027-03-03', sessions: [] }}
      emptyAction={<a href="/stores/3/classes">반·시간표 정하기</a>} />);
    expect(textOf(html)).toContain('오늘은 수업이 없어요');
    expect(html).toContain('data-testid="empty-state"');
    expect(html).toMatch(/<svg[^>]*aria-hidden="true"/);
    expect(html).toContain('href="/stores/3/classes"');
    expect(html).not.toContain('aria-label="오늘 출석 요약"');
  });
});

describe('태블릿 연결 코드', () => {
  it('4자리씩 끊어 보여 주고, 다시 볼 수 없다고 알린다', () => {
    const issued: KioskPairingCode = {
      pairingCode: 'ABCD2345', expiresAt: '2027-03-02T10:10:00',
      device: { deviceId: 1, name: '입구 태블릿', status: 'PAIRING', pairingExpiresAt: '2027-03-02T10:10:00',
        pairedAt: null, lastSeenAt: null, lockedAt: null, revokedAt: null },
    };
    const text = textOf(markup(<PairingCodeNotice issued={issued} onClose={noop} />));
    expect(text).toContain('ABCD-2345');
    expect(text).toContain('10:10까지 한 번만');
    expect(text).toContain('다시 볼 수 없어요');
  });
});
