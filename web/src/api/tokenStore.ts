// Access Token은 메모리에만 둔다 (저장소에 남기지 않는다). 새로고침하면 사라지고, 시작할 때 쿠키로 조용히 재발급한다.
// Refresh Token은 서버가 HttpOnly 쿠키로 주고받아 자바스크립트로 읽을 수 없다 (이슈 #13, docs/design/httponly-cookie.md).
// localStorage에는 "세션 있음" 표시만 둔다 (비밀 아님): HttpOnly 쿠키는 있는지조차 알 수 없어서,
// 시작할 때 재발급을 시도할지 이 표시로 정한다 (로그인한 적 없는 방문자에게 매번 401이 나지 않게)

const SESSION_HINT_KEY = 'hr-reward.hasSession';
// 쿠키 전환 전에 Refresh Token을 저장하던 키. 남아 있으면 시작할 때 지운다
const LEGACY_REFRESH_TOKEN_KEY = 'hr-reward.refreshToken';

let accessToken: string | null = null;

export const tokenStore = {
  getAccessToken: () => accessToken,

  hasSession: () => localStorage.getItem(SESSION_HINT_KEY) !== null,

  save(token: string) {
    accessToken = token;
    localStorage.setItem(SESSION_HINT_KEY, '1');
  },

  clear() {
    accessToken = null;
    localStorage.removeItem(SESSION_HINT_KEY);
  },

  removeLegacyTokens() {
    localStorage.removeItem(LEGACY_REFRESH_TOKEN_KEY);
    sessionStorage.removeItem(LEGACY_REFRESH_TOKEN_KEY);
  },
};
