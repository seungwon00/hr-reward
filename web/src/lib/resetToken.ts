// 비밀번호 재설정 토큰 처리 (설계 docs/design/account-recovery.md 6-3)
// - 메일 링크는 /reset-password#token=... 프래그먼트라 서버·프록시 접근 로그와 Referer에 남지 않는다
// - 페이지에 들어오면 토큰을 sessionStorage(새로고침 대비, 탭을 닫으면 사라짐)로 옮기고
//   history.replaceState로 주소창·방문 기록에서 지운다
// - 재설정이 성공하거나 토큰이 무효(A004)로 끝나면 sessionStorage에서도 지운다

const STORAGE_KEY = 'hr-reward.passwordResetToken';

/** "#token=abc" 형태의 프래그먼트에서 토큰을 꺼낸다. 없거나 비어 있으면 null */
export function extractResetToken(hash: string): string | null {
  const token = new URLSearchParams(hash.replace(/^#/, '')).get('token')?.trim();
  return token ? token : null;
}

type LocationLike = Pick<Location, 'pathname' | 'search' | 'hash'>;
type HistoryLike = Pick<History, 'state' | 'replaceState'>;
type StorageLike = Pick<Storage, 'getItem' | 'setItem' | 'removeItem'>;

/**
 * 주소의 토큰을 꺼내 저장소로 옮기고 주소창에서 지운 뒤 반환한다.
 * 주소에 토큰이 없으면(새로고침, React StrictMode의 두 번째 호출) 저장소의 값을 쓴다.
 * history.state는 그대로 넘긴다: 라우터가 state에 둔 방문 기록 위치 정보를 지우지 않기 위해서
 */
export function takeResetToken(
  location: LocationLike = window.location,
  history: HistoryLike = window.history,
  storage: StorageLike = sessionStorage,
): string | null {
  const fromHash = extractResetToken(location.hash);
  if (fromHash) {
    storage.setItem(STORAGE_KEY, fromHash);
    history.replaceState(history.state, '', location.pathname + location.search);
    return fromHash;
  }
  return storage.getItem(STORAGE_KEY);
}

export function clearResetToken(storage: StorageLike = sessionStorage): void {
  storage.removeItem(STORAGE_KEY);
}
