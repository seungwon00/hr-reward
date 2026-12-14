// @vitest-environment jsdom
import { useState } from 'react';
import { afterEach, describe, expect, it } from 'vitest';
import { button, cleanup, click, dialog, render, type, waitFor } from '@/test/dom';
import { usePrompt, type PromptOptions } from '@/lib/usePrompt';

// 훅만 확인하는 작은 화면: 버튼을 누르면 입력 다이얼로그를 열고 결과를 보여 준다
function Harness(options: Partial<PromptOptions>) {
  const [prompt, promptDialog] = usePrompt();
  const [result, setResult] = useState<string>('');
  const open = async () => {
    const value = await prompt({ title: '사유를 적어 주세요', label: '사유', maxLength: 10, confirmLabel: '보내기', ...options });
    setResult(value === null ? '(닫음)' : `[${value}]`);
  };
  return (
    <>
      {promptDialog}
      <button type="button" onClick={() => void open()}>열기</button>
      <output>{result}</output>
    </>
  );
}

const textarea = () => dialog()!.querySelector('textarea')!;
const count = () => dialog()!.querySelector('[data-testid="prompt-count"]')!.textContent;
const result = () => document.querySelector('output')!.textContent;

afterEach(cleanup);

describe('usePrompt (jsdom)', () => {
  it('필수면 비어 있거나 공백뿐일 때 확인 버튼을 누를 수 없다', async () => {
    await render(<Harness required />);
    await click(button('열기')!);
    await waitFor(dialog);

    expect(button('보내기', dialog()!)!.disabled).toBe(true);
    await type(textarea(), '   ');
    expect(button('보내기', dialog()!)!.disabled).toBe(true);
    await type(textarea(), '지각');
    expect(button('보내기', dialog()!)!.disabled).toBe(false);
  });

  it('글자 수를 서버 제한과 함께 보여 주고, 제한을 넘겨 입력할 수 없다', async () => {
    await render(<Harness />);
    await click(button('열기')!);
    await waitFor(dialog);

    expect(count()).toBe('0/10');
    expect(textarea().maxLength).toBe(10);
    await type(textarea(), '열두 글자 입력');
    expect(count()).toBe('8/10');
  });

  it('확인하면 앞뒤 공백을 뺀 글자, 닫으면 null', async () => {
    await render(<Harness />);
    await click(button('열기')!);
    await type(await waitFor(() => dialog() && textarea()), '  사유  ');
    await click(button('보내기', dialog()!)!);
    await waitFor(() => result() === '[사유]');

    await click(button('열기')!);
    await click(button('닫기', await waitFor(dialog))!);
    await waitFor(() => result() === '(닫음)');
  });

  it('선택 입력이면 비워 둔 채 확인할 수 있다 (빈 글자)', async () => {
    await render(<Harness />);
    await click(button('열기')!);
    await click(button('보내기', await waitFor(dialog))!);

    await waitFor(() => result() === '[]');
  });
});
