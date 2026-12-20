// @vitest-environment jsdom
import { act } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { StudentGroup } from '@/api/academy';
import { StudentGroupsPanel } from '@/components/academy/student-groups-panel';
import { StudentRegisterForm } from '@/components/academy/student-register-form';
import { button, cleanup, click, dialog, render, textOf, type, waitFor } from '@/test/dom';

const api = vi.hoisted(() => ({
  registerStudent: vi.fn(), closeStudentGroup: vi.fn(), reorderStudentGroups: vi.fn(), createStudentGroup: vi.fn(),
  renameStudentGroup: vi.fn(),
}));
vi.mock('@/api/academy', async (original) => ({ ...(await original<typeof import('@/api/academy')>()), ...api }));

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
    expect(textOf(d)).toContain('이 반 학생 2명은 "소속 없음"이 돼요');
    expect(api.closeStudentGroup).not.toHaveBeenCalled();

    await click(button('반 닫기', d)!);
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

  it('아래로 옮기면 전체 순서를 보낸다', async () => {
    await render(<StudentGroupsPanel storeId={3} groups={groups} onChanged={() => {}} />);

    await click(document.querySelector('[aria-label="초등부 아래로"]')!);
    await waitFor(() => api.reorderStudentGroups.mock.calls.length > 0);

    expect(api.reorderStudentGroups).toHaveBeenCalledWith(3, [2, 1]);
  });
});
