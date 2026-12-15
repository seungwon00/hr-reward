import { useParams } from 'react-router';
import { AcademyShell } from '@/components/academy/academy-shell';
import { ExchangeItemsPanel } from '@/components/academy/exchange-items-panel';
import { RewardRulesPanel } from '@/components/academy/reward-rules-panel';
import { StudentClosingPanel } from '@/components/academy/student-closing-panel';
import { StudentPointsPanel } from '@/components/academy/student-points-panel';
import { seoulToday } from '@/lib/schedule';

// 학생 포인트 (원장·실장): 학생별 포인트·교환, 출석 보상 규칙, 교환 상품, 학생 월 마감
export default function AcademyPointsPage() {
  const storeId = Number(useParams().storeId);
  return (
    <AcademyShell storeId={storeId} current="points" title="포인트" require="manager">
      {() => (
        <>
          <StudentPointsPanel storeId={storeId} />
          <RewardRulesPanel storeId={storeId} />
          <ExchangeItemsPanel storeId={storeId} couponsHref={`/stores/${storeId}/coupons`} />
          <StudentClosingPanel storeId={storeId} today={seoulToday()} />
        </>
      )}
    </AcademyShell>
  );
}
