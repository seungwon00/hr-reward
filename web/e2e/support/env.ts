/** E2E 백엔드 포트. 개발 서버(8080)와 겹치지 않게 (vite.config.ts의 preview 프록시도 이 값) */
export const E2E_API_PORT = 8081;

/** Mailpit API (docker compose / CI 서비스) */
export const MAILPIT_URL = process.env.MAILPIT_URL ?? 'http://localhost:8025';

/** 쿠키를 쓰는 POST(로그인·재발급·로그아웃·태블릿)에 필요한 CSRF 헤더 (AuthCsrfFilter) */
export const CSRF_HEADER = { 'X-Requested-With': 'XMLHttpRequest' };
