import { bootstrapSession } from '@/api/auth';

export interface StartView {
  showApp(): void;
  /** 서버에 연결할 수 없을 때. retry는 시작 절차를 처음부터 다시 밟는다 */
  showUnavailable(retry: () => Promise<void>): void;
}

// 앱 시작: 쿠키로 로그인 상태를 확인한 뒤 앱을 그린다. 서버 장애면 로그인 판단을 보류하고 안내 화면을 보여 준다
export async function startApp(view: StartView): Promise<void> {
  const result = await bootstrapSession();
  if (result === 'unavailable') {
    view.showUnavailable(() => startApp(view));
    return;
  }
  view.showApp();
}
