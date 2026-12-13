// 같은 브라우저의 다른 탭에 로그인·로그아웃을 알린다 (BroadcastChannel). 보낸 탭 자신은 받지 않는다.
// 지원하지 않는 환경에서는 아무것도 하지 않는다 (다른 탭은 다음 요청의 401로 알게 된다)

export type AuthMessage = 'login' | 'logout';

const CHANNEL_NAME = 'hr-reward:auth';

let channel: BroadcastChannel | null | undefined;

function getChannel(): BroadcastChannel | null {
  if (channel === undefined) {
    channel = typeof BroadcastChannel === 'undefined' ? null : new BroadcastChannel(CHANNEL_NAME);
  }
  return channel;
}

export function broadcastAuth(message: AuthMessage) {
  getChannel()?.postMessage(message);
}

export function onAuthMessage(listener: (message: AuthMessage) => void): () => void {
  const target = getChannel();
  if (!target) return () => {};
  const handler = (event: MessageEvent<AuthMessage>) => listener(event.data);
  target.addEventListener('message', handler);
  return () => target.removeEventListener('message', handler);
}

/** 테스트용: 다음 호출에서 채널을 새로 만든다 */
export function resetAuthChannel() {
  channel?.close();
  channel = undefined;
}
