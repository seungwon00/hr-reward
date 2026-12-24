// @vitest-environment jsdom
import { act } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { StudentDetail, StudentGroup } from '@/api/academy';
import { StudentDetailPanel } from '@/components/academy/student-detail';
import { StudentGroupsPanel } from '@/components/academy/student-groups-panel';
import { StudentRegisterForm } from '@/components/academy/student-register-form';
import { ApiError } from '@/api/client';
import { button, cleanup, click, dialog, render, textOf, type, waitFor } from '@/test/dom';

const api = vi.hoisted(() => ({
  getStudent: vi.fn(), recordConsent: vi.fn(),
  registerStudent: vi.fn(), closeStudentGroup: vi.fn(), reorderStudentGroups: vi.fn(), createStudentGroup: vi.fn(),
  renameStudentGroup: vi.fn(),
}));
vi.mock('@/api/academy', async (original) => ({ ...(await original<typeof import('@/api/academy')>()), ...api }));
// 학생 상세의 보호자 섹션은 이 테스트에서 보지 않는다
vi.mock('@/api/guardian', async (original) => ({
  ...(await original<typeof import('@/api/guardian')>()), getStudentGuardians: () => Promise.resolve({ guardians: [], activeCode: null }),
}));

const groups: StudentGroup[] = [
  { groupId: 1, name: '초등부', sortOrder: 1, studentCount: 2 },
  { groupId: 2, name: '중등부', sortOrder: 2, studentCount: 0 },
];
const input = (id: string) => document.getElementById(id) as HTMLInputElement;
const select = (id: string) => document.getElementById(id) as HTMLSelectElement;
const choose = (id: string, value: string) => act(async () => {
  select(id).value = value;
  select(id).dispatchEvent(new Event('change', { bubbles: true }));
});

beforeEach(() => {
  api.registerStudent.mockResolvedValue({ pin: '5821', student: {} });
  api.closeStudentGroup.mockResolvedValue(undefined);
  api.reorderStudentGroups.mockResolvedValue([]);
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

describe('학생 등록: 생년월일·추천 학년·소속 반 (설계 academy.md 15장)', () => {
  it('생년월일을 넣으면 추천 학년을 바로 고르고, 소속 반과 함께 보낸다', async () => {
    await render(<StudentRegisterForm storeId={3} classes={[]} groups={groups} today="2026-03-02" onRegistered={() => {}} />);

    await type(input('register-birth-date'), '2020-05-01');
    expect(select('register-grade').value).toBe('KINDER_7');
    expect(textOf(document.querySelector('[data-testid="grade-recommendation"]')!)).toBe('추천 학년: 7세');

    await choose('register-group', '1');
    await type(input('register-name'), '김하윤');
    await type(input('register-guardian-name'), '김보호');
    await click(input('consent-received'));
    await click(button('등록하고 PIN 발급')!);
    await waitFor(() => api.registerStudent.mock.calls.length > 0);

    expect(api.registerStudent).toHaveBeenCalledWith(3, expect.objectContaining({
      name: '김하윤', grade: 'KINDER_7', birthDate: '2020-05-01', groupId: 1,
    }));
  });

  it('원장님이 학년을 직접 고르면 생년월일을 바꿔도 덮어쓰지 않고 "추천대로" 버튼만 보인다', async () => {
    await render(<StudentRegisterForm storeId={3} classes={[]} groups={groups} today="2026-03-02" onRegistered={() => {}} />);

    await choose('register-grade', 'E2');
    await type(input('register-birth-date'), '2019-05-01');

    expect(select('register-grade').value).toBe('E2');
    await click(button('추천대로')!);
    expect(select('register-grade').value).toBe('E1');
  });

  it('등록하면 학년까지 모든 입력을 처음 값으로 되돌린다', async () => {
    const onRegistered = vi.fn();
    await render(<StudentRegisterForm storeId={3} classes={[]} groups={groups} today="2026-03-02" onRegistered={onRegistered} />);

    await type(input('register-name'), '김하윤');
    await choose('register-grade', 'H1');
    await type(input('register-birth-date'), '2010-05-01');
    await choose('register-group', '1');
    await type(input('register-guardian-name'), '김보호');
    await click(input('consent-received'));
    await click(button('등록하고 PIN 발급')!);
    await waitFor(() => onRegistered.mock.calls.length > 0);

    expect(input('register-name').value).toBe('');
    expect(select('register-grade').value).toBe('E1');
    expect(input('register-birth-date').value).toBe('');
    expect(select('register-group').value).toBe('');
    expect(input('register-guardian-name').value).toBe('');
    expect(input('consent-received').checked).toBe(false);
  });

  it('생년월일 없이도 등록된다 (선택 항목)', async () => {
    await render(<StudentRegisterForm storeId={3} classes={[]} groups={[]} today="2026-03-02" onRegistered={() => {}} />);

    await type(input('register-name'), '김민수');
    await type(input('register-guardian-name'), '김보호');
    await click(input('consent-received'));
    await click(button('등록하고 PIN 발급')!);
    await waitFor(() => api.registerStudent.mock.calls.length > 0);

    expect(api.registerStudent).toHaveBeenCalledWith(3, expect.objectContaining({ birthDate: null, groupId: null }));
  });
});

describe('소속 반 관리', () => {
  it('소속 학생이 있으면 몇 명인지 확인하고 닫는다', async () => {
    await render(<StudentGroupsPanel storeId={3} groups={groups} onChanged={() => {}} />);
    const row = document.querySelectorAll('[data-testid="student-group-row"]')[0];

    await click(button('닫기', row)!);
    const d = await waitFor(dialog);
    expect(textOf(d)).toContain('이 소속 반 학생 2명은 "소속 없음"이 돼요');
    expect(api.closeStudentGroup).not.toHaveBeenCalled();

    await click(button('소속 반 닫기', d)!);
    await waitFor(() => api.closeStudentGroup.mock.calls.length > 0);
    expect(api.closeStudentGroup).toHaveBeenCalledWith(3, 1);
  });

  it('소속 학생이 없으면 확인 없이 닫는다', async () => {
    await render(<StudentGroupsPanel storeId={3} groups={groups} onChanged={() => {}} />);
    const row = document.querySelectorAll('[data-testid="student-group-row"]')[1];

    await click(button('닫기', row)!);
    await waitFor(() => api.closeStudentGroup.mock.calls.length > 0);

    expect(dialog()).toBeNull();
    expect(api.closeStudentGroup).toHaveBeenCalledWith(3, 2);
  });

  it('"같은 이름" 오류는 이름을 고치거나 다른 작업을 시작하면 사라진다', async () => {
    api.createStudentGroup.mockRejectedValue(new ApiError(409, 'A010', '같은 이름의 소속 반이 있어요.'));
    await render(<StudentGroupsPanel storeId={3} groups={groups} onChanged={() => {}} />);
    const error = () => document.querySelector('[role="alert"]');

    await type(input('student-group-name'), '초등부');
    await click(button('만들기')!);
    await waitFor(error);
    expect(textOf(error()!)).toContain('같은 이름의 소속 반이 있어요.');

    await type(input('student-group-name'), '초등부 B');
    expect(error()).toBeNull();

    await click(button('만들기')!);
    await waitFor(error);
    await click(document.querySelector('[aria-label="초등부 아래로"]')!);
    expect(error()).toBeNull();
  });

  it('아래로 옮기면 전체 순서를 보낸다', async () => {
    await render(<StudentGroupsPanel storeId={3} groups={groups} onChanged={() => {}} />);

    await click(document.querySelector('[aria-label="초등부 아래로"]')!);
    await waitFor(() => api.reorderStudentGroups.mock.calls.length > 0);

    expect(api.reorderStudentGroups).toHaveBeenCalledWith(3, [2, 1]);
  });
});

describe('예전(v1) 동의서로 동의한 학생의 생년월일', () => {
  const detail = (consented: boolean): StudentDetail => ({
    student: {
      studentId: 7, name: '김민수', grade: 'E3', birthDate: null, age: null, group: null, status: 'ACTIVE',
      pinIssuedAt: '2027-03-02T10:00:00', leftAt: null, purgeAfter: null, classes: [],
    },
    consents: [{
      consentId: 1, kind: 'GRANT', method: 'PAPER', consentVersion: consented ? '2026-12-v2' : '2026-12-v1',
      guardianName: '김보호', recordedByName: '원장', evidenceNote: null, occurredAt: '2027-03-02T10:00:00',
    }],
    birthDateConsented: consented,
  });
  const panel = () => <StudentDetailPanel storeId={3} studentId={7} groups={[]} today="2027-03-02" onChanged={() => {}}
    onPinIssued={() => {}} onClose={() => {}} />;

  it('생년월일 칸을 막고 새 동의서(v2) 안내, "동의 다시 기록"으로 보호자 이름을 받아 기록하면 입력할 수 있다', async () => {
    api.getStudent.mockResolvedValue(detail(false));
    api.recordConsent.mockResolvedValue(detail(true));
    await render(panel());

    await waitFor(() => document.getElementById('student-edit-birth-date'));
    expect(input('student-edit-birth-date').disabled).toBe(true);
    expect(textOf(document.querySelector('[data-testid="birth-date-consent-notice"]')!))
      .toContain('생년월일을 넣으려면 새 동의서(v2)를 받아 다시 기록해 주세요.');

    await click(button('동의 다시 기록')!);
    const d = await waitFor(dialog);
    await type(d.querySelector<HTMLInputElement | HTMLTextAreaElement>('input, textarea')!, '김보호');
    await click(button('동의 기록', d)!);
    await waitFor(() => api.recordConsent.mock.calls.length > 0);

    expect(api.recordConsent).toHaveBeenCalledWith(3, 7, { received: true, guardianName: '김보호' });
    await waitFor(() => !input('student-edit-birth-date').disabled);
    expect(document.querySelector('[data-testid="birth-date-consent-notice"]')).toBeNull();
  });

  it('보호자 동의 기록은 최신순', async () => {
    const base = detail(true);
    api.getStudent.mockResolvedValue({
      ...base,
      consents: [
        { ...base.consents[0], consentId: 1, kind: 'GRANT', occurredAt: '2027-03-02T10:00:00' },
        { ...base.consents[0], consentId: 3, kind: 'WITHDRAW', occurredAt: '2027-05-10T09:00:00' },
        { ...base.consents[0], consentId: 2, kind: 'GRANT', occurredAt: '2027-04-01T09:00:00' },
      ],
    });
    await render(panel());

    await waitFor(() => document.querySelectorAll('[data-testid="consent-row"]').length === 3);
    expect([...document.querySelectorAll('[data-testid="consent-row"]')].map((r) => textOf(r).slice(0, 2)))
      .toEqual(['철회', '동의', '동의']);
    expect(textOf(document.querySelectorAll('[data-testid="consent-row"]')[1])).toContain('4/1');
  });

  it('지금 문안(v2)으로 동의한 학생은 바로 입력할 수 있다', async () => {
    api.getStudent.mockResolvedValue(detail(true));
    await render(panel());

    await waitFor(() => document.getElementById('student-edit-birth-date'));
    expect(input('student-edit-birth-date').disabled).toBe(false);
    expect(button('동의 다시 기록')).toBeNull();
  });
});
