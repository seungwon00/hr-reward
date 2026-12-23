import { useEffect, useState } from 'react';
import { Gift } from 'lucide-react';
import { getMyRewardProgress, type RewardProgress } from '@/api/reward';
import { couponLabel, progressMessage } from '@/lib/reward';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { Section } from '@/components/ui/section';

const TONE_STYLE = {
  good: 'text-emerald-700 dark:text-emerald-400',
  missed: 'text-amber-700 dark:text-amber-400',
  info: 'text-foreground',
};

/**
 * 이번 달 보상 진행 상황 (직원·매니저). 마감 전이라 실시간 계산이고, 실제 지급은 마감 스냅샷으로 판단한다.
 * 켜진 규칙이 없으면 카드를 그리지 않는다. refreshKey가 바뀌면(출근·퇴근 후) 다시 불러온다
 */
export function RewardProgressCard({ storeId, refreshKey }: { storeId: number; refreshKey: number }) {
  const handleError = useApiErrorHandler();
  const [progress, setProgress] = useState<RewardProgress[] | null>(null);

  useEffect(() => {
    let ignore = false;
    getMyRewardProgress(storeId)
      .then((r) => !ignore && setProgress(r))
      .catch((e: unknown) => {
        if (ignore) return;
        handleError(e);
        setProgress([]);
      });
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, refreshKey]);

  if (!progress || progress.length === 0) return null;

  return (
    <Section title="이번 달 보상 진행 상황">
      <div className="flex flex-col gap-3">
        <ul className="grid gap-3 sm:grid-cols-2">
          {progress.map((p) => <RewardProgressItem key={p.ruleId} progress={p} />)}
        </ul>
        <p className="text-xs text-muted-foreground">실제 지급은 월 마감 후 확정된 기록으로 판단해요.</p>
      </div>
    </Section>
  );
}

/** 규칙 하나의 진행 상황. 랜딩 미리보기도 예시 데이터로 이 컴포넌트를 쓴다 */
export function RewardProgressItem({ progress: p }: { progress: RewardProgress }) {
  // 서버가 진행 중인 이번 달을 집계하므로 아직 달이 끝나지 않은 상태
  const message = progressMessage(p, false);
  return (
    <li data-testid="reward-progress" className="flex flex-col gap-1.5 rounded-2xl border border-border p-4">
      <div className="flex items-center justify-between gap-2 text-sm">
        <span className="font-medium text-muted-foreground">{p.name}</span>
        <span className="flex items-center gap-1 rounded-full bg-violet-500/10 px-2 py-0.5 text-xs font-medium text-violet-700 dark:text-violet-300">
          <Gift className="h-3.5 w-3.5" /> {couponLabel(p.couponName, p.quantity)}
        </span>
      </div>
      <p className={`font-semibold ${TONE_STYLE[message.tone]}`}>{message.headline}</p>
      {message.detail && <p className="text-sm text-muted-foreground">{message.detail}</p>}
    </li>
  );
}
