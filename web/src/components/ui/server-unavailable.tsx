import { useState } from 'react';
import { buttonStyles } from '@/components/ui/button-styles';

export const SERVER_UNAVAILABLE_MESSAGE = '서버에 연결할 수 없어요. 잠시 후 다시 시도해 주세요';

// 시작할 때 로그인 상태를 확인하지 못한 경우(서버 장애·네트워크 오류). 로그아웃시키지 않고 다시 시도를 기다린다
export function ServerUnavailableScreen({ onRetry }: { onRetry: () => Promise<void> }) {
  const [retrying, setRetrying] = useState(false);

  const handleRetry = async () => {
    setRetrying(true);
    try {
      await onRetry();
    } finally {
      setRetrying(false);
    }
  };

  return (
    <main className="flex min-h-[100dvh] flex-col items-center justify-center gap-6 px-6 text-center font-geist">
      <p role="alert" className="text-lg">{SERVER_UNAVAILABLE_MESSAGE}</p>
      <button type="button" onClick={handleRetry} disabled={retrying} className={buttonStyles.primary}>
        {retrying ? '다시 연결하는 중...' : '다시 시도'}
      </button>
    </main>
  );
}
