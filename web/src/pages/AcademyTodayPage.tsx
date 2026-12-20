import { Link, useParams } from 'react-router';
import { Tablet } from 'lucide-react';
import { AcademyShell } from '@/components/academy/academy-shell';
import { TodayBoardPanel } from '@/components/academy/today-board';
import { buttonStyles } from '@/components/ui/button-styles';

// 학원 원장·실장의 첫 화면: 오늘 수업별 등원·미등원·지각 (학생이 입구 태블릿에 PIN을 누르면 바로 반영)
export default function AcademyTodayPage() {
  const storeId = Number(useParams().storeId);
  return (
    <AcademyShell storeId={storeId} current="today" title="오늘 출석" require="manager"
      header={{ description: '학생이 입구 태블릿에 PIN을 누르면 바로 반영돼요.' }}>
      {() => (
        <>
          <TodayBoardPanel storeId={storeId}
            emptyAction={<Link to={`/stores/${storeId}/classes`} className={buttonStyles.primarySmall}>반·시간표 정하기</Link>} />
          <KioskHint storeId={storeId} />
        </>
      )}
    </AcademyShell>
  );
}

function KioskHint({ storeId }: { storeId: number }) {
  return (
    <section className="flex items-start gap-4 rounded-3xl border border-dashed border-border p-6" data-testid="kiosk-hint">
      <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl bg-foreground/5 text-muted-foreground">
        <Tablet className="h-5 w-5" />
      </span>
      <div className="flex flex-col gap-1 text-sm">
        <p className="font-semibold">입구 태블릿으로 출석해요</p>
        <p className="text-muted-foreground">
          태블릿 브라우저에서 <span className="font-mono text-foreground">/kiosk</span> 주소를 열고,{' '}
          <Link to={`/stores/${storeId}/manage#kiosk-devices`} className="text-violet-600 hover:underline">설정 → 출석 태블릿</Link>
          에서 받은 연결 코드를 입력하세요. 출석 기록을 고치거나 사유 결석을 표시하려면{' '}
          <Link to={`/stores/${storeId}/students`} className="text-violet-600 hover:underline">학생</Link> 화면에서 학생을 고르세요.
        </p>
      </div>
    </section>
  );
}
