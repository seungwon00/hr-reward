import { ILLUSTRATIONS } from '@/components/illustrations';
import { EmptyState } from '@/components/ui/empty-state';
import { EmptyRoster } from '@/components/illustrations/empty-roster';
import {
  AcademyKioskDemo, AcademyPointsDemo, AcademyStaffPayDemo, AcademyTeacherDemo, AcademyTimetableDemo, AcademyTodayDemo,
  MiniClosingDemo, MiniCouponDemo, MiniKioskDemo, MiniMemberDemo, MiniOwnerDemo, MiniRecordDemo, MiniRewardDemo,
  StoreClockInDemo, StoreCouponsDemo, StorePayslipDemo, StoreRewardDemo, StoreScheduleDemo, StoreTodayDemo,
} from '@/components/landing/demos';
import { SceneAcademy } from '@/components/illustrations/scene-academy';
import { SceneStore } from '@/components/illustrations/scene-store';

// 개발 모드 전용 (/dev/illustrations): 직접 그린 일러스트를 한 화면에서 본다.
// 직접 제작을 유지할지, 라이선스가 명확한 외부 세트로 바꿀지 정할 때 쓴다 (설계 ui-refresh D8). 운영 빌드에는 없다

const sources = import.meta.glob('/src/components/illustrations/*.tsx', { query: '?raw', import: 'default', eager: true });
const sizeOf = (name: string) => {
  const file = Object.entries(sources).find(([path]) => path.endsWith(`/${toFile(name)}.tsx`));
  return file ? new TextEncoder().encode(String(file[1])).length : null;
};
const toFile = (name: string) => name.replace(/[A-Z]/g, (c, i) => `${i ? '-' : ''}${c.toLowerCase()}`);

function Board({ dark }: { dark: boolean }) {
  return (
    <div className={`${dark ? 'dark' : ''} rounded-3xl border border-border bg-background p-6 text-foreground`}>
      <p className="mb-4 text-sm font-semibold">{dark ? '다크 (미리보기만, 켜기는 범위 밖)' : '라이트'}</p>
      <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {ILLUSTRATIONS.map(({ name, use, Component }) => (
          <li key={name} className="flex flex-col items-center gap-2 rounded-2xl bg-foreground/[0.03] p-4 text-center">
            <Component className="h-24 w-auto text-foreground/60" />
            <Component className="h-12 w-auto text-foreground/60" />
            <p className="font-mono text-xs">{name}</p>
            <p className="text-xs text-muted-foreground">{use}</p>
            <p className="text-xs tabular-nums text-muted-foreground">{sizeOf(name)?.toLocaleString() ?? '?'} B</p>
          </li>
        ))}
      </ul>
      <div className="mt-6 rounded-2xl border border-border">
        <EmptyState illustration={EmptyRoster} title="아직 학생이 없어요"
          description="학생을 등록하면 PIN이 발급되고 태블릿으로 출석할 수 있어요." action={<span className="text-sm">[학생 등록 버튼 자리]</span>} />
      </div>
    </div>
  );
}

export default function IllustrationsPage() {
  return (
    <main className="mx-auto flex max-w-6xl flex-col gap-6 px-6 py-10 font-geist">
      <div className="flex flex-col gap-1">
        <h1 className="text-2xl font-semibold">일러스트 미리보기 (개발용)</h1>
        <p className="text-sm text-muted-foreground">
          직접 그린 인라인 SVG {ILLUSTRATIONS.length}개. 선은 글자색(currentColor), 면은 CSS 변수(index.css의 --illust-*). 파일 1개 4KB 이하.
        </p>
      </div>
      <Board dark={false} />
      <Board dark />
      <section className="flex flex-col gap-4">
        <div className="flex flex-col gap-1">
          <h2 className="text-xl font-semibold">랜딩 장면 그림 (2개)</h2>
          <p className="text-sm text-muted-foreground">
            components/illustrations/scene-*.tsx. 사람 없이 물건으로, 선 1.5px, 면은 팔레트 단색(--illust-yellow·sky·mint·violet), 회색은 보조 면에만. 1개 8KB 이하.
          </p>
        </div>
        <div className="grid gap-6 lg:grid-cols-2">
          {[['SceneStore · 매장', SceneStore], ['SceneAcademy · 학원', SceneAcademy]].map(([name, Art]) => {
            const Scene = Art as typeof SceneStore;
            return (
              <div key={name as string} className="flex flex-col gap-2">
                {/* 색 입힌 그림: 랜딩 카드와 같은 옅은 팔레트 배경 / 흰 배경 / 다크 */}
                <div className={`rounded-xl p-6 ${(name as string).startsWith('SceneStore') ? 'bg-pal-yellow-soft' : 'bg-pal-sky-soft'}`}><Scene className="h-auto w-full text-foreground/70" /></div>
                <div className="rounded-xl border bg-card p-6"><Scene className="h-auto w-full text-foreground/70" /></div>
                <div className="dark rounded-xl bg-background p-6 text-foreground"><Scene className="h-auto w-full text-foreground/70" /></div>
                <p className="font-mono text-xs">{name as string}</p>
              </div>
            );
          })}
        </div>
        <div className="flex flex-col gap-1">
        <h2 className="text-xl font-semibold">랜딩 예시 화면 (20개)</h2>
          <p className="text-sm text-muted-foreground">
            components/landing/demos. 숫자는 lib/landingDemo(실제 계산 함수). 움직이는 화면은 보일 때만 돌고, 움직임 줄이기 설정이면 마지막 화면에서 멈춰요.
          </p>
        </div>
        <h3 className="font-semibold">알바 매장</h3>
        <div className="grid items-start gap-6 sm:grid-cols-2 lg:grid-cols-3">
          <StoreTodayDemo eager />
          <StoreClockInDemo eager />
          <StorePayslipDemo eager />
          <StoreCouponsDemo eager />
          <StoreScheduleDemo eager />
          <StoreRewardDemo eager />
        </div>
        <h3 className="font-semibold">학원</h3>
        <div className="grid items-start gap-6 sm:grid-cols-2 lg:grid-cols-3">
          <AcademyKioskDemo eager />
          <AcademyTodayDemo eager />
          <AcademyTimetableDemo eager />
          <AcademyPointsDemo eager />
          <AcademyTeacherDemo eager />
          <AcademyStaffPayDemo eager />
        </div>
        <h3 className="font-semibold">작은 예시 화면 (첫 화면 / 의 흐름·역할)</h3>
        <div className="grid items-start gap-6 sm:grid-cols-2 lg:grid-cols-4">
          <MiniRecordDemo />
          <MiniClosingDemo />
          <MiniRewardDemo />
          <MiniCouponDemo />
          <MiniOwnerDemo />
          <MiniMemberDemo />
          <MiniKioskDemo />
        </div>
      </section>
    </main>
  );
}
