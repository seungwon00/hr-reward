// 로그인 후 돌아갈 경로(?next=). 주소창에서 누구나 바꿀 수 있는 값이라 앱 내부 경로만 허용한다 (open redirect 방지)

const DEFAULT_AFTER_LOGIN = '/stores';
// 로그인·회원가입으로 돌아가면 다시 로그인 화면이라 의미가 없다
const AUTH_PATHS = ['/login', '/signup'];
// eslint-disable-next-line no-control-regex
const CONTROL_CHARS = /[\u0000-\u001f\u007f]/;

/**
 * 앱 내부 경로면 그대로, 아니면 null.
 * - "/"로 시작해야 한다 ("https://evil.com", "evil.com" 거부)
 * - "//evil.com"은 프로토콜 상대 주소라 외부로 간다
 * - 역슬래시는 브라우저가 "/"로 바꿔 읽어서 "/\evil.com"이 "//evil.com"이 된다. 어디에 있든 거부
 * - 탭·줄바꿈 같은 제어 문자는 브라우저가 지우고 읽어서 "/\t/evil.com"이 "//evil.com"이 된다
 */
export function safeNextPath(raw: string | null | undefined): string | null {
  if (!raw || !raw.startsWith('/') || raw.startsWith('//')) return null;
  if (raw.includes('\\') || CONTROL_CHARS.test(raw)) return null;
  const pathname = raw.split(/[?#]/, 1)[0];
  if (AUTH_PATHS.includes(pathname)) return null;
  return raw;
}

/** 로그인 성공 후 이동할 경로 */
export const afterLoginPath = (raw: string | null | undefined) => safeNextPath(raw) ?? DEFAULT_AFTER_LOGIN;

/** 로그인 화면 주소. 돌아갈 경로가 안전할 때만 ?next=를 붙인다 */
export function loginPath(next?: string | null): string {
  const safe = safeNextPath(next);
  return safe ? `/login?next=${encodeURIComponent(safe)}` : '/login';
}

/** 이메일 인증 화면 주소. 인증을 마치면 돌아갈 경로가 안전할 때만 ?next=를 붙인다 (예: 매장 만들기) */
export function verifyEmailPath(next?: string | null): string {
  const safe = safeNextPath(next);
  return safe ? `/verify-email?next=${encodeURIComponent(safe)}` : '/verify-email';
}

/** 회원가입 화면 주소. 로그인 화면에서 넘어갈 때 돌아갈 경로를 이어 준다 */
export function signUpPath(next?: string | null): string {
  const safe = safeNextPath(next);
  return safe ? `/signup?next=${encodeURIComponent(safe)}` : '/signup';
}
