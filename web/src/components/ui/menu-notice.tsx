import { useState } from 'react';
import { X } from 'lucide-react';
import { readMenuNoticeSeen, saveMenuNoticeSeen } from '@/lib/menuNotice';

/** "메뉴가 바뀌었어요" 첫 안내 (설계 D10). 한 번 닫으면 이 기기에서 다시 안 보인다 */
export function MenuNotice() {
  const [seen, setSeen] = useState(readMenuNoticeSeen);
  if (seen) return null;

  const close = () => {
    saveMenuNoticeSeen();
    setSeen(true);
  };

  return (
    <div role="status" data-testid="menu-notice"
      className="flex items-start gap-3 rounded-2xl bg-accent-soft px-4 py-3 text-sm print:hidden">
      <p className="flex-1">
        <span className="font-semibold">메뉴가 바뀌었어요.</span>{' '}
        두 줄이던 메뉴를 한 줄로 정리했어요. 휴대폰에서는 화면 아래 탭으로 이동해요.
      </p>
      <button type="button" onClick={close} aria-label="메뉴 안내 닫기"
        className="-m-1 rounded-xl p-1 text-muted-foreground hover:bg-foreground/5 hover:text-foreground">
        <X className="h-4 w-4" aria-hidden="true" />
      </button>
    </div>
  );
}
