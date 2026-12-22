# 운영 메일 발송 점검

가입 인증 코드와 비밀번호 재설정 링크는 메일로만 전달된다. **이메일 인증을 마치기 전에는 서비스를 쓸 수 없으므로**(가입 → 인증 → 이용), 운영에서 메일이 안 나가면 신규 가입자는 아무것도 할 수 없다. 배포할 때마다 아래를 확인한다.

## 1. 환경변수

로컬 기본값은 docker-compose의 Mailpit(`localhost:1025`, 인증 없음)이다. 운영에서는 실제 SMTP 값을 서버의 환경변수(또는 서버에만 있는 `.env`)로 넣는다. **값은 Git에 올리지 않는다.**

```dotenv
# --- 메일 (운영 SMTP) ---
MAIL_HOST=
MAIL_PORT=
MAIL_USERNAME=
MAIL_PASSWORD=
MAIL_SMTP_AUTH=
MAIL_STARTTLS=
MAIL_FROM=
WEB_BASE_URL=
```

| 변수 | 쓰는 곳 | 설명 |
|---|---|---|
| `MAIL_HOST` | `spring.mail.host` | SMTP 서버 주소 |
| `MAIL_PORT` | `spring.mail.port` | 보통 `587`(STARTTLS). 설정이 STARTTLS만 지원하므로 `465`(SMTPS)는 쓰지 않는다 |
| `MAIL_USERNAME` | `spring.mail.username` | SMTP 계정 |
| `MAIL_PASSWORD` | `spring.mail.password` | SMTP 비밀번호(앱 비밀번호·API 키). 비밀값 |
| `MAIL_SMTP_AUTH` | `mail.smtp.auth` | 운영은 `true` (기본 `false`는 Mailpit용) |
| `MAIL_STARTTLS` | `mail.smtp.starttls.enable` | 운영은 `true` (기본 `false`는 Mailpit용) |
| `MAIL_FROM` | `app.mail.from` | 보내는 사람. `HR Reward <no-reply@실제도메인>`. 기본값 `no-reply@hr-reward.local`은 실제로 보낼 수 없는 주소라 반드시 바꾼다 |
| `WEB_BASE_URL` | `app.mail.web-base-url` | 메일 속 링크(비밀번호 재설정)의 웹 주소. 배포 주소로, 끝에 `/` 없이 |

**로컬과 홈서버의 차이** (`MAIL_PORT`는 앱이 메일을 보낼 SMTP 포트 전용, Mailpit 포트는 `MAILPIT_SMTP_PORT`로 따로):

| | 로컬 `.env` | 홈서버 `.env` |
|---|---|---|
| `MAIL_HOST` | `localhost` (비우면 기본값) | 운영 SMTP 주소 |
| `MAIL_PORT` | `1025` (Mailpit으로 보냄) | `587` 등 운영 값 |
| `MAIL_SMTP_AUTH` · `MAIL_STARTTLS` | `false` | `true` |
| `MAILPIT_SMTP_PORT` | `1025` (docker-compose의 Mailpit 호스트 포트) | 필요 없음 (Mailpit을 띄우지 않으면) |

로컬에서 Mailpit 포트를 바꾸려면 `MAILPIT_SMTP_PORT`와 `MAIL_PORT`를 같은 값으로 함께 바꾼다.

> **홈서버 Mailpit을 SSH 터널로 볼 때는 로컬과 다른 포트로 연다.** 예: `ssh -L 18025:localhost:8025 <홈서버>` → http://localhost:18025.
> 같은 포트(`-L 8025:...`)로 열면 터널이 `127.0.0.1:8025`를 먼저 잡아, 브라우저의 http://localhost:8025 가 로컬 도커 Mailpit이 아니라 홈서버 Mailpit을 보여 준다 (로컬 앱이 보낸 메일이 "안 온" 것처럼 보임). SMTP 포트 1025는 포워딩하지 않는다: 로컬 앱의 메일이 홈서버로 갈 수 있다.
> 포트 주인 확인: `netstat -ano | findstr LISTENING | findstr ":1025 :8025"` → PID를 `tasklist /FI "PID eq <PID>"`로 보면 `ssh.exe`는 터널, `com.docker.backend.exe`는 로컬 도커 Mailpit

- `MAIL_FROM`의 도메인에 SPF·DKIM(가능하면 DMARC)을 설정한다. 없으면 스팸함으로 가거나 거부된다
- 연결·응답 시간 제한은 5초(`application.yaml`). 메일 서버 상태는 헬스 체크에서 빠져 있다(`management.health.mail.enabled: false`): 메일 서버가 죽어도 앱은 UP이므로 아래 수신 확인을 따로 해야 한다

## 2. 홈서버에서 실제 수신 확인

배포 직후, 그리고 SMTP 설정을 바꿀 때마다 한다.

1. **설정 확인**: 앱 컨테이너(또는 프로세스)에 위 변수가 들어갔는지 확인한다. 값 자체를 로그·터미널 기록에 남기지 않도록 이름만 본다
   ```bash
   docker exec <앱 컨테이너> env | grep -E '^(MAIL_|WEB_BASE_URL)' | cut -d= -f1
   ```
   기동 로그의 SMTP 요약 한 줄로 실제 적용된 값을 확인한다 (비밀번호·사용자 이름 값은 찍히지 않음). 바로 아래에 `[mail]` 경고가 있으면 먼저 고친다
   ```bash
   docker logs <앱 컨테이너> 2>&1 | grep '\[mail\] SMTP'
   # 예: [mail] SMTP smtp.example.com:587 (auth=true, starttls=true, username=있음)
   ```
2. **SMTP 연결 확인** (홈서버에서 밖으로 나가는 포트가 막혀 있지 않은지. 가정용 회선은 25번을 막는 경우가 많다)
   ```bash
   openssl s_client -starttls smtp -connect "$MAIL_HOST:$MAIL_PORT" -quiet </dev/null
   ```
   `220` 인사말과 인증서 정보가 나오면 연결된 것
3. **가입 인증 메일**: 운영 웹에서 직접 받을 수 있는 주소(Gmail, Naver 등 서로 다른 메일 서비스 2곳 이상)로 가입한다
   - 1분 안에 "[HR Reward] 이메일 인증 코드" 메일이 받은편지함에 오는지 (스팸함이면 SPF·DKIM 확인)
   - 보낸 사람이 `MAIL_FROM`과 같은지, 제목·본문 한글이 깨지지 않는지
   - 코드를 입력하면 인증이 끝나고 `/stores`로 들어가지는지
4. **비밀번호 재설정 메일**: 로그인 화면 → 비밀번호 찾기로 같은 주소에 요청
   - 메일 속 링크가 `WEB_BASE_URL`로 시작하는지, 눌러서 재설정이 되는지
5. **발송 로그 확인**: 발송은 별도 스레드에서 하고 실패해도 사용자 응답은 정상이다. 메일마다 한 줄씩 남으므로 메일이 안 오면 앱 로그에서 찾는다
   ```bash
   docker logs <앱 컨테이너> 2>&1 | grep '\[mail\]'
   ```
   | 로그 | 뜻 |
   |---|---|
   | `[mail] 보냄: MailMessage[to=h***@gmail.com, ...]` | SMTP 서버가 받았다. 안 왔으면 받는 쪽(스팸함, SPF·DKIM) 문제. 로컬이면 보고 있는 Mailpit이 맞는지 확인 (위 SSH 터널 주의) |
   | `[mail] 발송 실패: ... - <원인>` | SMTP 단계 실패. 원인과 스택 트레이스가 함께 찍힌다 |
   | `[mail] 트랜잭션이 커밋되지 않아 보내지 않음: ...` | 가입 등 처리가 롤백돼 보내지 않음 |
   | `[mail] 비밀번호 재설정: 가입되지 않았거나 탈퇴한 이메일이라 보내지 않음` | 재설정 요청은 항상 202라 로그로만 구분된다 |
   | 아무 줄도 없음 | 요청이 429(재발송 60초 대기·횟수 제한)였는지 확인 |

   로그에는 받는 주소가 가려져(`h***@gmail.com`) 찍히고 본문(코드·링크)은 찍히지 않는다. 흔한 원인: 인증 실패(`AuthenticationFailedException`, 앱 비밀번호 필요), 연결 시간 초과(포트 막힘), 보낸 사람 주소 거부(`MAIL_FROM`이 SMTP 계정에 허용되지 않음)
6. 확인용으로 만든 계정은 정리한다 (탈퇴 기능이 생기기 전에는 DB에서 직접)

## 3. 체크리스트

- [ ] 운영 SMTP 값 8개 설정 (`MAIL_SMTP_AUTH`·`MAIL_STARTTLS`는 `true`)
- [ ] `MAIL_FROM` 도메인 SPF·DKIM
- [ ] `WEB_BASE_URL`이 배포 주소
- [ ] 홈서버에서 SMTP 포트로 나가는 연결 확인
- [ ] 서로 다른 메일 서비스 2곳에서 인증 메일 받은편지함 수신
- [ ] 비밀번호 재설정 링크 동작
- [ ] 기동 로그의 `[mail] SMTP ...` 한 줄이 운영 값이고 `[mail]` 경고 없음
- [ ] 시험 메일마다 `[mail] 보냄` 로그, `[mail] 발송 실패` 없음
