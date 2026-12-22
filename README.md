# HR Reward

소규모 매장·회사를 위한 출퇴근·근태 관리와 직원 보상(쿠폰) 서비스.

## 기술 스택

- **백엔드**: Java 21, Spring Boot, Spring Data JPA, Spring Security(JWT), Flyway, Gradle
- **데이터**: MySQL 8, Redis (리프레시 토큰, 재설정 토큰·인증 코드, 요청 횟수 제한)
- **웹**: React, TypeScript, Vite, Tailwind CSS (`web/`)
- **로컬 개발**: Docker Compose (MySQL, Redis, Mailpit), Testcontainers (테스트)

## 로컬 실행

필요한 도구: JDK 21, Node.js, Docker, (시드 스크립트용) bash·curl

### 1. 환경변수 파일

```bash
cp .env.example .env
```

`.env`는 Git에 올라가지 않는다. 아래 세 비밀값은 기본값이 없어서 비어 있으면 백엔드가 기동하지 않는다.
각각 따로 생성해서 넣는다 (같은 값을 쓰지 않는다).

```bash
openssl rand -base64 32   # → JWT_SECRET
openssl rand -base64 32   # → VERIFICATION_CODE_SECRET (이메일 인증 코드 HMAC 키)
openssl rand -base64 32   # → STUDENT_PIN_SECRET (학원 학생 PIN HMAC 키)
```

### 2. MySQL·Redis·Mailpit

```bash
docker compose up -d
```

### 3. 백엔드 (http://localhost:8080)

```bash
./gradlew bootRun
```

기본 프로필 `local`이 프로젝트 루트의 `.env`를 읽는다. 테이블은 기동 시 Flyway가 만든다.

### 4. 웹 (http://localhost:5173)

```bash
cd web
npm install
npm run dev
```

개발 서버가 `/api` 요청을 백엔드로 넘긴다. 자세한 내용은 [`web/README.md`](web/README.md).

### 5. 메일 확인 (Mailpit, http://localhost:8025)

로컬에서는 메일을 실제로 보내지 않고 Mailpit에 쌓는다. 가입 인증 코드, 비밀번호 재설정 링크를 여기서 확인한다.

앱은 `MAIL_PORT`(로컬 `.env`는 `1025` 그대로)로 보내고, Mailpit의 호스트 포트는 `MAILPIT_SMTP_PORT`(기본 `1025`)로 따로 정한다.
운영에서는 실제 SMTP를 쓴다 (홈서버 `.env`의 `MAIL_PORT`는 `587` 등 운영 값). 환경변수 목록과 홈서버에서 실제 수신을 확인하는 절차는 [`docs/deploy/mail.md`](docs/deploy/mail.md).
이메일 인증을 마쳐야 서비스를 쓸 수 있으므로 배포 때마다 확인한다.

### 6. 테스트 계정 (시드 스크립트)

```bash
./scripts/seed-local.sh
```

계정 5개(사장님·매니저·직원 3명)와 "테스트 카페", 이번 주 근무 일정을 만든다.
가입 인증 코드는 Mailpit API에서 읽어 이메일 인증까지 마친다. 공통 비밀번호는 `Test1234!`.
자세한 내용과 지난달 근무·보상 데이터는 [`scripts/README.md`](scripts/README.md).

## 테스트

```bash
./gradlew test              # 백엔드 (Docker 필요: Testcontainers)
cd web && npm test          # 웹
```
