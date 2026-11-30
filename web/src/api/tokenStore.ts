// Access Token은 메모리(XSS로 저장소를 읽어도 노출되지 않도록), Refresh Token은 localStorage에 둔다.
// TODO: Refresh Token을 HttpOnly 쿠키로 전환

const REFRESH_TOKEN_KEY = 'hr-reward.refreshToken';

let accessToken: string | null = null;

export const tokenStore = {
  getAccessToken: () => accessToken,

  getRefreshToken: () => localStorage.getItem(REFRESH_TOKEN_KEY),

  save(tokens: { accessToken: string; refreshToken: string }) {
    accessToken = tokens.accessToken;
    localStorage.setItem(REFRESH_TOKEN_KEY, tokens.refreshToken);
  },

  clear() {
    accessToken = null;
    localStorage.removeItem(REFRESH_TOKEN_KEY);
  },
};
