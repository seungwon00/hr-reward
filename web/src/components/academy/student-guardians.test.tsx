// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { Student, StudentDetail } from '@/api/academy';
import type { LinkedGuardian, StudentGuardians } from '@/api/guardian';
import { PinReveal } from '@/components/academy/pin-card';
import { StudentDetailPanel } from '@/components/academy/student-detail';
import { StudentGuardiansPanel } from '@/components/academy/student-guardians-panel';
import { button, cleanup, click, dialog, render, textOf, type, waitFor } from '@/test/dom';

// 원장·실장 학생 상세 "보호자" (PR 6b): 연결 코드 1회 표시·복사·폐기·인쇄 안내문, 보호자 목록·해제(최대 4명),
// 앱 철회 배너, 서면 동의로 되살릴 때 새 PIN 안내

const api = vi.hoisted(() => ({
  getStudentGuardians: vi.fn(), issueLinkCode: vi.fn(), revokeLinkCode: vi.fn(), removeGuardian: vi.fn(),
  getStudent: vi.fn(), recordConsent: vi.fn(),
}));
vi.mock('@/api/guardian', async (o) => ({
  ...(await o<typeof import('@/api/guardian')>()), getStudentGuardians: api.getStudentGuardians,
  issueLinkCode: api.issueLinkCode, revokeLinkCode: api.revokeLinkCode, removeGuardian: api.removeGuardian,
}));
vi.mock('@/api/academy', async (o) => ({
  ...(await o<typeof import('@/api/academy')>()), getStudent: api.getStudent, recordConsent: api.recordConsent,
}));

const guardian = (linkId: number, name: string): LinkedGuardian => ({
  linkId, name, email: `g${linkId}@test.com`, linkedAt: '2027-03-02T10:00:00',
});
const none: StudentGuardians = { guardians: [], activeCode: null };
const panel = () => <StudentGuardiansPanel storeId={3} studentId={7} studentName="김민준" academyName="한빛학원" active />;
const ISSUED = { code: 'ABCDEFGH23', expiresAt: '2027-03-09T10:00:00' };

beforeEach(() => {
  api.getStudentGuardians.mockResolvedValue(none);
  api.issueLinkCode.mockResolvedValue(ISSUED);
  api.revokeLinkCode.mockResolvedValue(undefined);
  api.removeGuardian.mockResolvedValue(undefined);
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
  vi.unstubAllGlobals();
});

describe('연결 코드', () => {
  it('발급하면 한 번만 보여 준다: 읽기 쉽게 끊은 코드·만료·안내, 화면 읽기(aria-live). 다시 그리면 원문은 없다', async () => {
    await render(panel());
    await waitFor(() => button('연결 코드 발급') && !button('연결 코드 발급')!.disabled);
    api.getStudentGuardians.mockResolvedValue({ guardians: [], activeCode: { createdAt: '2027-03-02T10:00:00', expiresAt: ISSUED.expiresAt, expired: false } });

    await click(button('연결 코드 발급')!);
    const reveal = await waitFor(() => document.querySelector<HTMLElement>('[data-testid="link-code-reveal"]'));

    expect(textOf(reveal.querySelector('[data-testid="link-code"]')!)).toBe('ABCDE-FGH23');
    expect(reveal.querySelector('[aria-live="polite"]')!.textContent).toContain('ABCDE-FGH23');
    expect(textOf(reveal)).toContain('3월 9일 10:00까지');
    expect(textOf(reveal)).toContain('이 화면을 벗어나면 코드를 다시 볼 수 없어요');
    expect(textOf(reveal)).toContain('코드는 보호자에게 직접 전달하세요');

    // 새로고침·다른 화면 → 원문은 서버에도 없어 "발급한 코드가 있어요"만
    await render(panel());
    const pending = await waitFor(() => document.querySelector('[data-testid="pending-code"]'));
    expect(textOf(pending)).toContain('발급한 코드가 있어요 · 3월 9일 만료');
    expect(document.body.textContent).not.toContain('ABCDE-FGH23');
  });

  it('복사: 되면 "복사했어요", 안 되면(HTTPS 아님 등) "복사하지 못했어요"와 함께 코드 글자를 골라 둔다', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    vi.stubGlobal('navigator', { ...navigator, clipboard: { writeText } });
    await render(panel());
    await waitFor(() => button('연결 코드 발급') && !button('연결 코드 발급')!.disabled);
    await click(button('연결 코드 발급')!);
    await waitFor(() => button('코드 복사'));

    await click(button('코드 복사')!);
    expect(writeText).toHaveBeenCalledWith('ABCDEFGH23');
    expect(textOf(await waitFor(() => document.querySelector('[data-testid="copy-status"]')!.textContent ? document.querySelector('[data-testid="copy-status"]') : null)!))
      .toBe('복사했어요.');

    vi.stubGlobal('navigator', { ...navigator, clipboard: undefined });
    await click(button('코드 복사')!);
    await waitFor(() => document.querySelector('[data-testid="copy-status"]')!.textContent!.includes('못했어요'));
    expect(textOf(document.querySelector('[data-testid="copy-status"]')!)).toBe('복사하지 못했어요. 코드를 골라 두었으니 직접 복사해 주세요.');
    expect(window.getSelection()!.toString()).toBe('ABCDE-FGH23');
  });

  it('인쇄용 연결 안내문: 학원·학생·코드·기한·접속 주소', async () => {
    await render(panel());
    await waitFor(() => button('연결 코드 발급') && !button('연결 코드 발급')!.disabled);
    await click(button('연결 코드 발급')!);

    const guide = await waitFor(() => document.querySelector<HTMLElement>('[data-testid="link-guide"]'));
    expect(guide.className).toContain('hidden');
    expect(guide.className).toContain('print:flex');
    const text = textOf(guide);
    expect(text).toContain('한빛학원 보호자 앱 연결 안내');
    expect(text).toContain('김민준 학생');
    expect(text).toContain('ABCDE-FGH23');
    expect(text).toContain('3월 9일 10:00까지');
    expect(text).toContain(`${window.location.origin}/guardian/link`);
  });

  it('폐기는 확인 뒤', async () => {
    await render(panel());
    await waitFor(() => button('연결 코드 발급') && !button('연결 코드 발급')!.disabled);
    await click(button('연결 코드 발급')!);
    await waitFor(() => document.querySelector('[data-testid="link-code-reveal"]'));

    await click(button('폐기')!);
    await click(button('폐기', (await waitFor(dialog))!)!);
    await waitFor(() => api.revokeLinkCode.mock.calls.length > 0);
    expect(api.revokeLinkCode).toHaveBeenCalledWith(3, 7);
    await waitFor(() => !document.querySelector('[data-testid="link-code-reveal"]'));
  });
});

describe('연결된 보호자', () => {
  it('이름·이메일·연결 시각, 해제는 확인 다이얼로그 뒤', async () => {
    api.getStudentGuardians.mockResolvedValue({ guardians: [guardian(11, '김엄마'), guardian(12, '김아빠')], activeCode: null });
    await render(panel());
    const rows = await waitFor(() => {
      const found = document.querySelectorAll('[data-testid="guardian-row"]');
      return found.length === 2 ? [...found] : null;
    });
    expect(textOf(rows[0])).toContain('김엄마');
    expect(textOf(rows[0])).toContain('g11@test.com');
    expect(textOf(rows[0])).toContain('3월 2일 10:00 연결');
    expect(textOf(document.querySelector('[data-testid="student-guardians"] h3')!)).toContain('2/4명');

    await click(button('해제', rows[1])!);
    const d = await waitFor(dialog);
    expect(textOf(d)).toContain('김아빠 님의 연결을 해제할까요?');
    await click(button('해제', d)!);
    await waitFor(() => api.removeGuardian.mock.calls.length > 0);
    expect(api.removeGuardian).toHaveBeenCalledWith(3, 7, 12);
  });

  it('4명이면 발급 버튼을 막고 이유를 알린다', async () => {
    api.getStudentGuardians.mockResolvedValue({
      guardians: [guardian(1, '가'), guardian(2, '나'), guardian(3, '다'), guardian(4, '라')], activeCode: null,
    });
    await render(panel());
    await waitFor(() => document.querySelector('[data-testid="guardian-full"]'));
    expect(button('연결 코드 발급')!.disabled).toBe(true);
  });
});

const student = (over: Partial<Student> = {}): Student => ({
  studentId: 7, name: '김민준', grade: 'E3', birthDate: null, age: null, group: null, status: 'CONSENT_WITHDRAWN',
  pinIssuedAt: null, leftAt: null, purgeAfter: '2027-03-05', classes: [], ...over,
});
const withdrawnByApp: StudentDetail = {
  student: student(),
  consents: [
    { consentId: 1, kind: 'GRANT', method: 'PAPER', consentVersion: '2026-12-v2', guardianName: '김보호', recordedByName: '원장',
      evidenceNote: null, occurredAt: '2027-03-01T10:00:00' },
    { consentId: 2, kind: 'WITHDRAW', method: 'APP', consentVersion: '2026-12-v2', guardianName: '김엄마', recordedByName: null,
      evidenceNote: null, occurredAt: '2027-03-02T11:00:00' },
  ],
  birthDateConsented: true,
};

describe('앱 철회와 되살리기', () => {
  it('앱 철회 배너: 누가·파기 예정일(서버 날짜) + 서면 동의 다시 기록 → 새 PIN이면 되살림으로 알린다', async () => {
    const onPinIssued = vi.fn();
    api.getStudent.mockResolvedValue(withdrawnByApp);
    api.recordConsent.mockResolvedValue({
      ...withdrawnByApp, student: student({ status: 'ACTIVE', purgeAfter: null, pinIssuedAt: '2027-03-03T09:00:00' }), pin: '4821',
    });
    await render(<StudentDetailPanel storeId={3} studentId={7} groups={[]} today="2027-03-03" academyName="한빛학원"
      onChanged={() => {}} onPinIssued={onPinIssued} />);

    const banner = await waitFor(() => document.querySelector<HTMLElement>('[data-testid="app-withdrawal-banner"]'));
    expect(textOf(banner)).toContain('김엄마님이 앱에서 동의를 철회했어요 · 3월 5일 파기 예정');

    await click(button('서면 동의 다시 기록', banner)!);
    const d = await waitFor(dialog);
    expect(textOf(d)).toContain('새 PIN이 발급되고, 수강 수업·생년월일은 다시 입력해야 해요');
    await type(d.querySelector<HTMLInputElement | HTMLTextAreaElement>('input, textarea')!, '김보호');
    await click(button('동의 기록', d)!);
    await waitFor(() => onPinIssued.mock.calls.length > 0);

    expect(onPinIssued).toHaveBeenCalledWith(expect.objectContaining({ pin: '4821' }), { restored: true });
  });

  it('서면 철회는 배너가 없다', async () => {
    api.getStudent.mockResolvedValue({
      ...withdrawnByApp,
      consents: [{ ...withdrawnByApp.consents[1], method: 'PAPER', guardianName: '김보호', recordedByName: '원장' }],
    });
    await render(<StudentDetailPanel storeId={3} studentId={7} groups={[]} today="2027-03-03" onChanged={() => {}} onPinIssued={() => {}} />);
    await waitFor(() => document.querySelector('[data-testid="consent-row"]'));
    expect(document.querySelector('[data-testid="app-withdrawal-banner"]')).toBeNull();
  });

  it('되살린 PIN 카드: "새 PIN이 발급됐어요" + 수강 수업·생년월일 다시 입력 안내', async () => {
    await render(<PinReveal issued={{ student: student({ status: 'ACTIVE' }), pin: '4821' }} academyName="한빛학원" restored
      onClose={() => {}} />);
    const reveal = document.querySelector<HTMLElement>('[data-testid="pin-reveal"]')!;
    expect(reveal.getAttribute('role')).toBe('status');
    expect(textOf(reveal)).toContain('새 PIN이 발급됐어요. 학생 카드를 다시 출력해 주세요');
    expect(textOf(reveal.querySelector('[data-testid="restored-notice"]')!)).toContain('수강 수업과 생년월일은 지워졌으니 다시 입력해 주세요');
    expect(textOf(reveal.querySelector('[data-testid="pin"]')!)).toBe('4821');
  });
});
