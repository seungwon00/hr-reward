import { Printer } from 'lucide-react';
import type { StudentPin } from '@/api/academy';
import { buttonStyles } from '@/components/ui/button-styles';
import { gradeLabel } from '@/lib/academy';

/**
 * 등록·재발급 직후 PIN을 한 번만 보여 준다. 서버는 원문을 저장하지 않아 닫으면 다시 볼 수 없다 (재발급만 가능).
 * 인쇄하면 이 카드만 종이에 나온다 (학생·보호자에게 전달용)
 */
export function PinReveal({ issued, academyName, restored = false, onClose }: {
  issued: StudentPin;
  academyName: string;
  /** 동의 철회 뒤 서면 동의를 다시 기록해 되살린 학생의 새 PIN */
  restored?: boolean;
  onClose: () => void;
}) {
  return (
    <section role="status" data-testid="pin-reveal"
      className="flex flex-col gap-4 rounded-3xl border-2 border-violet-400/60 bg-violet-500/5 p-6 print:border-0 print:bg-transparent print:p-0">
      <div className="flex flex-wrap items-start justify-between gap-3 print:hidden">
        <div>
          <p className="font-semibold">
            {restored ? '새 PIN이 발급됐어요. 학생 카드를 다시 출력해 주세요' : `${issued.student.name} 학생의 출석 PIN`}
          </p>
          <p className="text-sm text-muted-foreground">이 화면을 닫으면 다시 볼 수 없어요. 잃어버리면 재발급하세요.</p>
          {restored && (
            <p className="text-sm text-muted-foreground" data-testid="restored-notice">
              예전 PIN은 쓸 수 없어요. 수강 수업과 생년월일은 지워졌으니 다시 입력해 주세요.
            </p>
          )}
        </div>
        <div className="flex gap-2">
          <button type="button" className={`${buttonStyles.secondary} flex items-center gap-2 bg-background`} onClick={() => window.print()}>
            <Printer className="h-4 w-4" /> PIN 카드 인쇄
          </button>
          <button type="button" className={buttonStyles.primarySmall} onClick={onClose}>확인했어요</button>
        </div>
      </div>
      <PinCard issued={issued} academyName={academyName} />
    </section>
  );
}

export function PinCard({ issued, academyName }: { issued: StudentPin; academyName: string }) {
  return (
    <div data-testid="pin-card"
      className="mx-auto flex w-full max-w-sm flex-col items-center gap-3 rounded-3xl border border-border bg-background p-6 text-center print:max-w-xs print:border-foreground">
      <p className="text-sm text-muted-foreground print:text-foreground">{academyName} 출석 번호</p>
      <p className="text-lg font-semibold">
        {issued.student.name} <span className="text-sm font-normal text-muted-foreground">{gradeLabel(issued.student.grade)}</span>
      </p>
      <p data-testid="pin" className="font-mono text-5xl font-semibold tracking-[0.3em] tabular-nums">{issued.pin}</p>
      <p className="text-xs text-muted-foreground print:text-foreground">
        학원 입구 태블릿에 이 번호를 누르면 등원·하원이 기록돼요. 다른 사람에게 알려 주지 마세요.
      </p>
    </div>
  );
}
