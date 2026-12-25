import { execFileSync } from 'node:child_process';
import path from 'node:path';

/**
 * 로컬에서 반복 실행할 때 요청 횟수 제한(가입 IP 시간당 10회 등)에 걸리지 않게 로컬 Redis의 횟수 제한 키(rl:*)만 지운다.
 * 서버 코드·제한값은 그대로. CI는 매번 새 Redis라 하지 않는다. localhost가 아니면 아무것도 하지 않는다
 */
export default function globalSetup() {
  if (process.env.CI) return;
  const redisHost = process.env.REDIS_HOST ?? 'localhost';
  if (!['localhost', '127.0.0.1'].includes(redisHost)) return;
  const root = path.resolve(import.meta.dirname, '..', '..');
  execFileSync('docker', ['compose', 'exec', '-T', 'redis', 'sh', '-c',
    "redis-cli --scan --pattern 'rl:*' | xargs -r redis-cli del > /dev/null"], { cwd: root, stdio: 'inherit' });
}
