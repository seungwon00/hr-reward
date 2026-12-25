// E2E 백엔드 기동 (playwright.config.ts의 webServer가 부른다).
// 개발 DB·서버와 겹치지 않게 별도 스키마 hr_reward_e2e + 포트 8081로 띄운다. Flyway가 빈 스키마에 테이블을 만든다.
// 로컬: docker compose의 MySQL에 스키마를 만들고 앱 계정에 권한을 준다 (root 비밀번호는 컨테이너 환경변수에서 읽는다).
// CI: 서비스 컨테이너가 이미 hr_reward_e2e를 만들어 두므로 E2E_SKIP_DB_SETUP=1로 건너뛴다.
// 로그는 web/e2e-logs/backend.log (CI 실패 시 artifact)
import { spawn, spawnSync } from 'node:child_process';
import { createWriteStream, existsSync, mkdirSync, readdirSync } from 'node:fs';
import os from 'node:os';
import path from 'node:path';

const root = path.resolve(import.meta.dirname, '..', '..');
const isWindows = process.platform === 'win32';
const run = (cmd, args, options = {}) => {
  const result = spawnSync(cmd, args, { cwd: root, stdio: 'inherit', ...options });
  if (result.status !== 0) {
    console.error(`실패: ${cmd} ${args.join(' ')}`);
    process.exit(result.status ?? 1);
  }
};

if (!process.env.E2E_SKIP_DB_SETUP) {
  const sql = 'CREATE DATABASE IF NOT EXISTS hr_reward_e2e CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci; '
    + "GRANT ALL PRIVILEGES ON hr_reward_e2e.* TO '$MYSQL_USER'@'%';";
  run('docker', ['compose', 'exec', '-T', 'mysql', 'sh', '-c', `mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "${sql}" 2>/dev/null`]);
}

// Windows는 .bat을 cmd로 실행한다. 현재 폴더 검색이 꺼진 환경(NoDefaultCurrentDirectoryInExePath)도 있어 .\\로 적는다
if (isWindows) run('cmd', ['/c', '.\\gradlew.bat', 'bootJar', '-x', 'test', '-q']);
else run('./gradlew', ['bootJar', '-x', 'test', '-q']);
const libs = path.join(root, 'build', 'libs');
const jar = readdirSync(libs).find((f) => f.endsWith('.jar') && !f.endsWith('-plain.jar'));
if (!jar) {
  console.error('bootJar 결과를 찾지 못함');
  process.exit(1);
}

// 앱은 Java 21 (build.gradle toolchain). JAVA_HOME이 다른 버전일 수 있으므로 E2E_JAVA → Gradle이 받아 둔 JDK 21 → JAVA_HOME → PATH 순
function javaCommand() {
  if (process.env.E2E_JAVA) return process.env.E2E_JAVA;
  const exe = isWindows ? 'java.exe' : 'java';
  const jdks = path.join(os.homedir(), '.gradle', 'jdks');
  if (existsSync(jdks)) {
    const jdk21 = readdirSync(jdks).find((d) => /[-_]21[-_.]/.test(d) && existsSync(path.join(jdks, d, 'bin', exe)));
    if (jdk21) return path.join(jdks, jdk21, 'bin', exe);
  }
  if (process.env.JAVA_HOME && existsSync(path.join(process.env.JAVA_HOME, 'bin', exe))) {
    return path.join(process.env.JAVA_HOME, 'bin', exe);
  }
  return 'java';
}

const logDir = path.join(root, 'web', 'e2e-logs');
if (!existsSync(logDir)) mkdirSync(logDir);
const log = createWriteStream(path.join(logDir, 'backend.log'));
// 웹은 vite preview(4173)에서 같은 출처로 부르지만 브라우저가 Origin을 붙이므로 그 출처를 CORS 허용 목록에 둔다
const backend = spawn(javaCommand(), ['-jar', path.join(libs, jar), '--cors.allowed-origins=http://localhost:4173'], {
  cwd: root, // local 프로필이 루트의 .env를 읽는다
  env: { ...process.env, SERVER_PORT: '8081', DB_NAME: 'hr_reward_e2e' },
});
backend.stdout.pipe(log);
backend.stderr.pipe(log);
backend.stderr.pipe(process.stderr);
backend.on('exit', (code) => process.exit(code ?? 0));
for (const signal of ['SIGINT', 'SIGTERM']) process.on(signal, () => backend.kill(signal));
