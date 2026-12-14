import { useCallback, useId, useRef, useState, type ReactNode } from 'react';
import {
  AlertDialog, AlertDialogAction, AlertDialogCancel, AlertDialogContent, AlertDialogDescription, AlertDialogFooter,
  AlertDialogHeader, AlertDialogTitle,
} from '@/components/ui/alert-dialog';

export interface PromptOptions {
  title: string;
  description?: ReactNode;
  /** 입력칸 이름 (예: "거절 사유 (선택)") */
  label: string;
  placeholder?: string;
  /** 서버 제한과 같은 최대 글자 수 */
  maxLength: number;
  /** true면 공백만 있을 때 확인 버튼을 끈다 */
  required?: boolean;
  confirmLabel: string;
  cancelLabel?: string;
  danger?: boolean;
}

/**
 * 사유를 입력받는 확인 다이얼로그 (useConfirm과 같은 방식). 확인이면 입력한 글자(앞뒤 공백 제거), 닫기·Esc면 null.
 *   const [prompt, dialog] = usePrompt();
 *   const reason = await prompt({ title: '거절할까요?', label: '거절 사유 (선택)', maxLength: 200, confirmLabel: '거절' });
 *   if (reason === null) return;
 */
export function usePrompt() {
  const [request, setRequest] = useState<{ options: PromptOptions; resolve: (value: string | null) => void } | null>(null);
  const [open, setOpen] = useState(false);
  const [value, setValue] = useState('');
  const inputRef = useRef<HTMLTextAreaElement>(null);
  const inputId = useId();

  const prompt = useCallback((options: PromptOptions) => new Promise<string | null>((resolve) => {
    setValue('');
    setRequest({ options, resolve });
    setOpen(true);
  }), []);

  const finish = (result: string | null) => {
    setOpen(false);
    request?.resolve(result);
  };

  const options = request?.options;
  const blocked = options?.required === true && value.trim() === '';
  const dialog = (
    <AlertDialog open={open} onOpenChange={(next) => { if (!next) finish(null); }}>
      {options && (
        // 열리면 닫기 버튼 대신 입력칸에 바로 쓸 수 있게
        <AlertDialogContent {...(options.description ? {} : { 'aria-describedby': undefined })}
          onOpenAutoFocus={(e) => { e.preventDefault(); inputRef.current?.focus(); }}>
          <AlertDialogHeader>
            <AlertDialogTitle>{options.title}</AlertDialogTitle>
            {options.description && (
              <AlertDialogDescription asChild><div>{options.description}</div></AlertDialogDescription>
            )}
          </AlertDialogHeader>
          <div className="flex flex-col gap-1">
            <label htmlFor={inputId} className="text-sm font-medium text-muted-foreground">{options.label}</label>
            <textarea id={inputId} ref={inputRef} rows={3} value={value} maxLength={options.maxLength}
              placeholder={options.placeholder} aria-describedby={`${inputId}-count`}
              onChange={(e) => setValue(e.target.value)}
              className="resize-none rounded-2xl border border-border bg-foreground/5 px-3 py-2.5 text-sm focus:border-violet-400/70 focus:outline-none" />
            <p id={`${inputId}-count`} data-testid="prompt-count" className="self-end text-xs tabular-nums text-muted-foreground">
              {value.length}/{options.maxLength}
            </p>
          </div>
          <AlertDialogFooter>
            <AlertDialogCancel>{options.cancelLabel ?? '닫기'}</AlertDialogCancel>
            <AlertDialogAction danger={options.danger} disabled={blocked}
              onClick={(e) => {
                if (blocked) { e.preventDefault(); return; }
                finish(value.trim());
              }}>
              {options.confirmLabel}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      )}
    </AlertDialog>
  );

  return [prompt, dialog] as const;
}
