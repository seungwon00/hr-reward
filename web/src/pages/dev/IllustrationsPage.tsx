import { ILLUSTRATIONS } from '@/components/illustrations';
import { EmptyState } from '@/components/ui/empty-state';
import { EmptyRoster } from '@/components/illustrations/empty-roster';
import { LANDING_ART } from '@/lib/landing';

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
          <h2 className="text-xl font-semibold">랜딩 그림 ({Object.keys(LANDING_ART).length}개)</h2>
          <p className="text-sm text-muted-foreground">
            public/landing/*.svg. 장면 그림과 휴대폰·태블릿 목업. 랜딩에서는 장식(aria-hidden), 첫 화면 밖은 loading="lazy", 1개 30KB 이하.
          </p>
        </div>
        <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {Object.entries(LANDING_ART).map(([key, art]) => (
            <li key={key} className="flex flex-col items-center gap-2 rounded-2xl border border-border p-4 text-center">
              <img src={art.src} alt="" width={art.width} height={art.height} className="h-auto max-h-72 w-auto max-w-full" />
              <p className="font-mono text-xs">{art.src}</p>
            </li>
          ))}
        </ul>
      </section>
    </main>
  );
}
