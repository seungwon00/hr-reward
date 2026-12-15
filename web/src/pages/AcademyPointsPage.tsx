import { useParams } from 'react-router';
import { Gift } from 'lucide-react';
import { AcademyShell } from '@/components/academy/academy-shell';

// 학생 포인트 (출석 N회·개근 → 포인트 → 간식 쿠폰). 이번에는 자리만
export default function AcademyPointsPage() {
  const storeId = Number(useParams().storeId);
  return (
    <AcademyShell storeId={storeId} current="points" title="포인트" require="manager">
      {() => (
        <section data-testid="points-coming-soon"
          className="flex items-start gap-4 rounded-3xl border border-dashed border-border p-6">
          <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl bg-foreground/5 text-muted-foreground">
            <Gift className="h-5 w-5" />
          </span>
          <div className="flex flex-col gap-1">
            <p className="font-semibold">출석 포인트는 준비 중이에요</p>
            <p className="text-sm text-muted-foreground">
              출석 N번·개근하면 포인트가 쌓이고, 원장님이 간식 쿠폰으로 바꿔 줄 수 있게 돼요.
              학생은 태블릿에서 바로 내 포인트와 다음 보상까지 남은 횟수를 봐요.
            </p>
          </div>
        </section>
      )}
    </AcademyShell>
  );
}
