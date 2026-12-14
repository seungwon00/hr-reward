import { useCallback, useState, type ReactNode } from 'react';
import {
  AlertDialog, AlertDialogAction, AlertDialogCancel, AlertDialogContent, AlertDialogDescription, AlertDialogFooter,
  AlertDialogHeader, AlertDialogTitle,
} from '@/components/ui/alert-dialog';

export interface ConfirmOptions {
  title: string;
  /** 제목 아래 설명 (문장 또는 화면 요소) */
  description?: ReactNode;
  confirmLabel: string;
  /** 기본 "닫기". null이면 확인 버튼 하나짜리 알림 (결과는 항상 확인으로 본다) */
  cancelLabel?: string | null;
  /** 되돌리기 어려운 동작이면 빨간 확인 버튼 */
  danger?: boolean;
}

/**
 * 브라우저 기본 확인 창 대신 쓰는 확인 다이얼로그. confirm(...)이 확인이면 true, 취소·Esc면 false로 끝난다.
 * 돌려받은 dialog 요소를 화면 어딘가에 그려 둔다:
 *   const [confirm, dialog] = useConfirm();
 *   if (!(await confirm({ title: '취소할까요?', confirmLabel: '취소하기' }))) return;
 */
export function useConfirm() {
  const [request, setRequest] = useState<{ options: ConfirmOptions; resolve: (ok: boolean) => void } | null>(null);
  const [open, setOpen] = useState(false);

  const confirm = useCallback((options: ConfirmOptions) => new Promise<boolean>((resolve) => {
    setRequest({ options, resolve });
    setOpen(true);
  }), []);

  // 닫는 애니메이션 동안 내용이 비지 않게 request는 남겨 둔다
  const finish = (ok: boolean) => {
    setOpen(false);
    request?.resolve(ok);
  };

  const options = request?.options;
  const dialog = (
    <AlertDialog open={open} onOpenChange={(next) => { if (!next) finish(false); }}>
      {options && (
        // 설명이 없으면 aria-describedby를 비워 Radix 경고를 막는다
        <AlertDialogContent {...(options.description ? {} : { 'aria-describedby': undefined })}>
          <AlertDialogHeader>
            <AlertDialogTitle>{options.title}</AlertDialogTitle>
            {/* 설명이 화면 요소면 <p> 안에 넣을 수 없어서 div로 그린다 */}
            {options.description && (
              <AlertDialogDescription asChild><div>{options.description}</div></AlertDialogDescription>
            )}
          </AlertDialogHeader>
          <AlertDialogFooter>
            {options.cancelLabel !== null && <AlertDialogCancel>{options.cancelLabel ?? '닫기'}</AlertDialogCancel>}
            <AlertDialogAction danger={options.danger} onClick={() => finish(true)}>{options.confirmLabel}</AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      )}
    </AlertDialog>
  );

  return [confirm, dialog] as const;
}
