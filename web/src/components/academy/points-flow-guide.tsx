import { buttonStyles } from '@/components/ui/button-styles';
import { ACADEMY_WORDS } from '@/lib/orgTerms';

/**
 * 포인트·쿠폰 맨 위 흐름 안내: ① 출석하면 포인트 → ② 포인트로 상품 교환 → ③ 학원에서 쿠폰 사용.
 * 규칙이나 상품이 없으면(설정 전) 크게 펼쳐 빈 단계에 만들기 버튼(원장·실장만)을 두고, 설정을 마치면 한 줄로 접는다.
 * 단계는 번호와 글자로 구분한다 (그림만으로 구분하지 않는다)
 */
export function PointsFlowGuide({ ruleCount, itemCount, canManage, onOpen }: {
  /** 켜진 포인트 규칙 수 (모르면 null) */
  ruleCount: number | null;
  /** 켜진 교환 상품 수 (모르면 null) */
  itemCount: number | null;
  canManage: boolean;
  onOpen: (tab: 'rules' | 'items' | 'coupons') => void;
}) {
  const needsRule = ruleCount === 0;
  const needsItem = itemCount === 0;
  const [earn, exchange, use] = ACADEMY_WORDS.flowSteps;
  const steps = [
    { label: earn, todo: needsRule ? { text: '포인트 규칙을 먼저 만들어요', button: '포인트 규칙 만들기', tab: 'rules' as const } : null },
    { label: exchange, todo: needsItem ? { text: '교환 상품을 만들어요', button: '교환 상품 만들기', tab: 'items' as const } : null },
    { label: use, todo: null },
  ];

  const list = (
    <ol className="grid gap-2 sm:grid-cols-3" aria-label="포인트 흐름">
      {steps.map((step, index) => (
        <li key={step.label} className="flex flex-col gap-2 rounded-2xl bg-foreground/[0.03] px-4 py-3" data-testid="flow-step">
          <p className="flex items-center gap-2 font-medium">
            <span aria-hidden="true" className="flex size-6 shrink-0 items-center justify-center rounded-full bg-violet-600 text-xs font-bold text-white">
              {index + 1}
            </span>
            <span><span className="sr-only">{index + 1}단계: </span>{step.label}</span>
          </p>
          {step.todo && (
            <div className="flex flex-col items-start gap-2 text-sm">
              <p className="text-muted-foreground">{step.todo.text}</p>
              {canManage && (
                <button type="button" className={buttonStyles.primarySmall} onClick={() => onOpen(step.todo!.tab)}>
                  {step.todo.button}
                </button>
              )}
            </div>
          )}
        </li>
      ))}
    </ol>
  );

  if (needsRule || needsItem) {
    return (
      <section className="flex flex-col gap-3 rounded-2xl border border-violet-300/60 p-4" aria-labelledby="points-flow-title" data-testid="points-flow" data-open="true">
        <h2 id="points-flow-title" className="text-lg font-semibold">포인트는 이렇게 쓰여요</h2>
        {list}
      </section>
    );
  }
  return (
    <details className="rounded-2xl border border-border px-4 py-2 text-sm" data-testid="points-flow" data-open="false">
      <summary className="cursor-pointer text-muted-foreground">
        포인트 흐름: ① {earn} → ② {exchange} → ③ {use}
      </summary>
      <div className="pt-3">{list}</div>
    </details>
  );
}
