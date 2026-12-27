import { useState } from 'react';
import { Link, useParams } from 'react-router';
import { Tablet } from 'lucide-react';
import { AcademyShell } from '@/components/academy/academy-shell';
import { AttendanceNoticesPanel } from '@/components/academy/attendance-notices-panel';
import { TodayBoardPanel } from '@/components/academy/today-board';
import { buttonStyles } from '@/components/ui/button-styles';
import { ACADEMY_WORDS } from '@/lib/orgTerms';
import { seoulToday } from '@/lib/schedule';

// 학원 원장·실장의 첫 화면: 오늘 수업별 등원·미등원·지각 (학생이 입구 태블릿에 PIN을 누르면 바로 반영)
export default function AcademyTodayPage() {
  const storeId = Number(useParams().storeId);
  return (
    <AcademyShell storeId={storeId} current="today" title="오늘 출석" require="manager"
      header={{ description: '학생이 입구 태블릿에 PIN을 누르면 바로 반영돼요.' }}>
      {() => <Today storeId={storeId} />}
    </AcademyShell>
  );
}

function Today({ storeId }: { storeId: number }) {
  // 결석 연락을 확인하면 그날 수업이 사유 결석으로 바뀌므로 출석 보드를 다시 불러온다
  const [boardKey, setBoardKey] = useState(0);
  return (
    <>
      <TodayBoardPanel key={boardKey} storeId={storeId}
        emptyAction={<Link to={`/stores/${storeId}/classes`} className={buttonStyles.primarySmall}>{ACADEMY_WORDS.lessonsMenu} 정하기</Link>} />
      <AttendanceNoticesPanel storeId={storeId} source={{ date: seoulToday() }} canDecide
        onDecided={() => setBoardKey((k) => k + 1)} />
      <KioskHint storeId={storeId} />
    </>
  );
}

/** 태블릿 안내: 매일 보는 화면이라 한 줄로 작게 (자세한 연결 방법은 설정 → 출석 태블릿) */
function KioskHint({ storeId }: { storeId: number }) {
  return (
    <p className="flex items-start gap-2 text-sm text-muted-foreground" data-testid="kiosk-hint">
      <Tablet className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
      <span>
        입구 태블릿은 <span className="font-mono text-foreground">/kiosk</span> 주소에서{' '}
        <Link to={`/stores/${storeId}/manage#kiosk-devices`} className="text-violet-600 hover:underline">설정 → 출석 태블릿</Link>
        의 연결 코드로 연결해요. 출석 기록 수정·사유 결석은{' '}
        <Link to={`/stores/${storeId}/students`} className="text-violet-600 hover:underline">학생</Link> 화면에서 해요.
      </span>
    </p>
  );
}
