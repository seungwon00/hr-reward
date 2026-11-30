// Access Token은 메모리(XSS로 저장소를 읽어도 노출되지 않도록)에 둔다.
// Refresh Token은 "로그인 유지"면 localStorage(브라우저를 닫아도 유지), 아니면 sessionStorage(탭을 닫으면 삭제)에 둔다.
// TODO: Refresh Token을 HttpOnly 쿠키로 전환

const REFRESH_TOKEN_KEY = 'hr-reward.refreshToken';

let accessToken: string | null = null;

export const tokenStore = {
  getAccessToken: () => accessToken,

  getRefreshToken: () =>
    sessionStorage.getItem(REFRESH_TOKEN_KEY) ?? localStorage.getItem(REFRESH_TOKEN_KEY),

  /**
   * @param persist true면 localStorage, false면 sessionStorage.
   *   생략하면(재발급) 기존 Refresh Token이 있던 저장소를 그대로 쓴다.
   */
  save(tokens: { accessToken: string; refreshToken: string }, persist?: boolean) {
    const useLocal = persist ?? localStorage.getItem(REFRESH_TOKEN_KEY) !== null;
    accessToken = tokens.accessToken;
    (useLocal ? sessionStorage : localStorage).removeItem(REFRESH_TOKEN_KEY);
    (useLocal ? localStorage : sessionStorage).setItem(REFRESH_TOKEN_KEY, tokens.refreshToken);
  },

  clear() {
    accessToken = null;
    localStorage.removeItem(REFRESH_TOKEN_KEY);
    sessionStorage.removeItem(REFRESH_TOKEN_KEY);
  },
};
