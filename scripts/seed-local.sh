#!/usr/bin/env bash
# 로컬 개발용 테스트 데이터 생성: 계정 5개, "테스트 카페", 오늘(실행 시각 기준)과 이번 주 남은 날의 근무 일정.
# 실행 중인 로컬 API를 호출해서 만든다 (DB에 직접 넣지 않으므로 검증 규칙이 그대로 적용된다).
#
# 사용법:
#   1) docker compose up -d && ./gradlew bootRun   (API: http://localhost:8080, Mailpit: http://localhost:8025)
#   2) ./scripts/seed-local.sh                       (다른 주소면 API_URL=http://... MAILPIT_URL=http://... ./scripts/seed-local.sh)
#
# 가입할 때 현재 약관(GET /terms)에 동의하고, 가입 메일로 온 인증 코드를 Mailpit API에서 읽어 이메일 인증까지 한다
# (운영에 개발용 우회 API를 만들지 않으려고 실제 메일 경로를 쓴다).
# 여러 번 실행해도 된다: 이미 있는 계정·매장·소속은 그대로 쓰고, 겹치는 근무 일정은 건너뛴다.
# 계정 비밀번호는 로컬 테스트 전용이다. 운영 환경에서 실행하지 말 것.
#
# 필요한 도구: bash, curl, node (JSON 파싱용, web/ 개발에 이미 필요)

set -euo pipefail

API_URL="${API_URL:-http://127.0.0.1:8080}"
MAILPIT_URL="${MAILPIT_URL:-http://127.0.0.1:8025}"
PASSWORD="Test1234!"
STORE_NAME="테스트 카페"

# 이메일 | 이름 | 휴대폰 | 역할
ACCOUNTS=(
  "owner@hr-reward.local|김사장|01000000001|OWNER"
  "manager@hr-reward.local|이매니저|01000000002|MANAGER"
  "staff1@hr-reward.local|박직원|01000000003|EMPLOYEE"
  "staff2@hr-reward.local|최직원|01000000004|EMPLOYEE"
  "staff3@hr-reward.local|정직원|01000000005|EMPLOYEE"
)

# ---------- helpers ----------

# 표준입력 JSON에서 JS 식으로 값 꺼내기. 예: json '.accessToken'  /  json '.find(s => s.name === "x")?.storeId'
json() {
  node -e '
    let d = ""; process.stdin.on("data", c => d += c).on("end", () => {
      const v = (new Function("d", "return d" + process.argv[1]))(JSON.parse(d));
      process.stdout.write(v === undefined || v === null ? "" : String(v));
    });' "$1"
}

# call METHOD PATH [TOKEN] [BODY] → 응답 본문은 전역 BODY, HTTP 상태는 전역 STATUS
# (명령 치환 $(...) 안에서 부르면 전역 변수가 사라지므로 직접 호출한다)
call() {
  local method=$1 path=$2 token=${3:-} data=${4:-}
  local tmp req
  tmp=$(mktemp)
  req=$(mktemp)
  local args=(-s -o "$tmp" -w '%{http_code}' -X "$method" "$API_URL$path" -H 'Content-Type: application/json; charset=utf-8')
  # CSRF 헤더: AuthCsrfFilter가 auth(login·reissue·logout)와 키오스크 POST에 요구한다 (없으면 403 A012)
  args+=(-H 'X-Requested-With: XMLHttpRequest')
  [[ -n $token ]] && args+=(-H "Authorization: Bearer $token")
  # 본문은 파일로 넘긴다: Windows에서 명령행 인자로 넘기면 한글(UTF-8)이 깨진다
  if [[ -n $data ]]; then
    printf '%s' "$data" >"$req"
    args+=(--data-binary "@$req")
  fi
  STATUS=$(curl "${args[@]}") || { rm -f "$tmp" "$req"; echo "API에 연결할 수 없습니다: $API_URL (bootRun 실행 중인지 확인)" >&2; exit 1; }
  BODY=$(cat "$tmp")
  rm -f "$tmp" "$req"
}

# expect "허용 상태들" 설명
expect() {
  if [[ ! " $1 " == *" $STATUS "* ]]; then
    echo "실패: $2 (HTTP $STATUS) $BODY" >&2
    exit 1
  fi
}

# Mailpit API로 인증 코드 메일 읽기
#   mailpit latest EMAIL       → 이 주소로 온 가장 최근 인증 코드 메일 ID (없으면 빈 값)
#   mailpit code EMAIL PREV_ID → PREV_ID가 아닌(새로 온) 가장 최근 인증 코드 메일의 6자리 코드. 메일은 비동기로
#                                발송되므로 최대 15초 기다린다. PREV_ID가 비어 있으면 이미 와 있는 메일도 쓴다
# 검색어의 한글은 명령행 인자로 넘기면 Windows에서 깨지므로 JS 유니코드 이스케이프로 쓴다 ("인증 코드")
mailpit() {
  node -e '
    const [mode, base, email, prev = ""] = process.argv.slice(1);
    const query = `to:"${email}" subject:"인증 코드"`;
    const latest = async () => {
      const res = await fetch(`${base}/api/v1/search?limit=1&query=${encodeURIComponent(query)}`);
      if (!res.ok) throw new Error(`Mailpit search HTTP ${res.status}`);
      return (await res.json()).messages?.[0]?.ID ?? "";
    };
    (async () => {
      if (mode === "latest") return process.stdout.write(await latest());
      for (let i = 0; i < 30; i++) {
        const id = await latest();
        if (id && id !== prev) {
          const message = await (await fetch(`${base}/api/v1/message/${id}`)).json();
          const code = />(\d{6})</.exec(message.HTML ?? "")?.[1];
          if (!code) throw new Error(`인증 코드를 찾지 못함: 메일 ${id}`);
          return process.stdout.write(code);
        }
        await new Promise((r) => setTimeout(r, 500));
      }
      throw new Error(`${email}로 온 인증 코드 메일이 없습니다`);
    })().catch((e) => { console.error(e.message); process.exit(1); });' "$1" "$MAILPIT_URL" "$2" "${3:-}"
}

# verify_email 이메일 토큰 이전메일ID 방금가입(1/0)
# 가입 직후면 가입 메일의 코드를, 기존 미인증 계정이면 재발송해서 받은 코드를 쓴다
verify_email() {
  local email=$1 token=$2 prev=$3 signed_up=$4 code
  call GET /api/v1/users/me "$token"
  expect 200 "내 정보 $email"
  [[ $(json '.emailVerified' <<<"$BODY") == true ]] && return 0
  if [[ $signed_up != 1 ]]; then
    prev=$(mailpit latest "$email")
    call POST /api/v1/auth/email-verification/send "$token"
    if [[ $STATUS == 429 ]]; then
      # 60초 안에 보낸 코드가 있다. 이미 쓰였을 수 있으니 쿨다운이 지나면 새로 받는다
      echo "$email: 인증 코드 재발송 대기 (60초)"
      sleep 61
      call POST /api/v1/auth/email-verification/send "$token"
    fi
    expect 202 "인증 코드 재발송 $email"
  fi
  code=$(mailpit code "$email" "$prev")
  call POST /api/v1/auth/email-verification/verify "$token" "{\"code\":\"$code\"}"
  expect "204 409" "이메일 인증 $email" # 409: 이미 인증됨
  VERIFIED=$((VERIFIED + 1))
}

# ---------- 1. 계정 (약관 동의 → 가입 → 로그인 → 이메일 인증) ----------

curl -s -o /dev/null "$MAILPIT_URL/api/v1/info" \
  || { echo "Mailpit에 연결할 수 없습니다: $MAILPIT_URL (docker compose up -d 확인)" >&2; exit 1; }

call GET /api/v1/terms
expect 200 "약관 조회"
AGREED_TERMS=$(node -e '
  let d = ""; process.stdin.on("data", c => d += c).on("end", () =>
    process.stdout.write(JSON.stringify(JSON.parse(d).map(t => ({ type: t.type, version: t.version })))));' <<<"$BODY")

declare -A TOKEN NAME
VERIFIED=0
for entry in "${ACCOUNTS[@]}"; do
  IFS='|' read -r email name phone _ <<<"$entry"
  prev_mail=""
  signed_up=0
  # 로그인부터 해 본다: 가입은 IP당 10회/시간 제한이 있어, 이미 있는 계정까지 가입을 시도하면 몇 번 재실행만으로 막힌다
  call POST /api/v1/auth/login "" "{\"email\":\"$email\",\"password\":\"$PASSWORD\"}"
  if [[ $STATUS == 401 ]]; then
    prev_mail=$(mailpit latest "$email")
    call POST /api/v1/auth/signup "" \
      "{\"email\":\"$email\",\"password\":\"$PASSWORD\",\"name\":\"$name\",\"phone\":\"$phone\",\"agreedTerms\":$AGREED_TERMS}"
    expect 201 "가입 $email (409면 이미 다른 비밀번호로 가입된 계정)"
    signed_up=1
    call POST /api/v1/auth/login "" "{\"email\":\"$email\",\"password\":\"$PASSWORD\"}"
  fi
  expect 200 "로그인 $email"
  TOKEN[$email]=$(json '.accessToken' <<<"$BODY")
  NAME[$email]=$name
  verified_before=$VERIFIED
  verify_email "$email" "${TOKEN[$email]}" "$prev_mail" "$signed_up"
  # 액세스 토큰에는 발급 당시의 인증 여부가 담긴다: 방금 인증했으면 다시 로그인해 인증됨이 담긴 토큰을 받는다
  # (인증 전 토큰으로는 매장·소속 API가 403 A008)
  if ((VERIFIED > verified_before)); then
    call POST /api/v1/auth/login "" "{\"email\":\"$email\",\"password\":\"$PASSWORD\"}"
    expect 200 "인증 후 다시 로그인 $email"
    TOKEN[$email]=$(json '.accessToken' <<<"$BODY")
  fi
done
OWNER=owner@hr-reward.local
echo "계정 ${#ACCOUNTS[@]}개 준비 (이번에 이메일 인증 $VERIFIED개)"

# ---------- 2. 매장 ----------

call GET /api/v1/me/stores "${TOKEN[$OWNER]}"
expect 200 "내 매장 조회"
STORE_ID=$(json ".find(s => s.name === \"$STORE_NAME\" && s.role === \"OWNER\")?.storeId" <<<"$BODY")
if [[ -z $STORE_ID ]]; then
  call POST /api/v1/stores "${TOKEN[$OWNER]}" "{\"name\":\"$STORE_NAME\",\"address\":\"서울시 테스트구 1\"}"
  expect 201 "매장 생성"
  STORE_ID=$(json '.storeId' <<<"$BODY")
  echo "매장 생성: $STORE_NAME (id $STORE_ID)"
else
  echo "기존 매장 사용: $STORE_NAME (id $STORE_ID)"
fi
STORE="/api/v1/stores/$STORE_ID"

# ---------- 3. 소속 (초대 코드 가입 → 승인 → 역할) ----------

call POST "$STORE/invitation" "${TOKEN[$OWNER]}" '{}'
expect 201 "초대 코드 발급"
CODE=$(json '.code' <<<"$BODY")

for entry in "${ACCOUNTS[@]}"; do
  IFS='|' read -r email _ _ role <<<"$entry"
  [[ $role == OWNER ]] && continue
  call POST /api/v1/stores/join "${TOKEN[$email]}" "{\"code\":\"$CODE\"}"
  expect "201 409" "가입 신청 ${NAME[$email]}" # 409: 이미 소속 또는 신청 중
done

call GET "$STORE/members" "${TOKEN[$OWNER]}"
expect 200 "직원 목록"
MEMBERS=$BODY
declare -A MEMBER_ID
for entry in "${ACCOUNTS[@]}"; do
  IFS='|' read -r email name _ role <<<"$entry"
  MEMBER_ID[$email]=$(json ".find(m => m.name === \"$name\")?.memberId" <<<"$MEMBERS")
  [[ $role == OWNER ]] && continue
  status=$(json ".find(m => m.name === \"$name\")?.status" <<<"$MEMBERS")
  current_role=$(json ".find(m => m.name === \"$name\")?.role" <<<"$MEMBERS")
  if [[ $status == PENDING ]]; then
    call POST "$STORE/members/${MEMBER_ID[$email]}/approve" "${TOKEN[$OWNER]}"
    expect 200 "승인 $name"
    current_role=EMPLOYEE
  fi
  if [[ $role == MANAGER && $current_role != MANAGER ]]; then
    call PATCH "$STORE/members/${MEMBER_ID[$email]}/role" "${TOKEN[$OWNER]}" '{"role":"MANAGER"}'
    expect 200 "매니저 지정 $name"
  fi
done
echo "직원 4명 소속 완료 (매니저 1, 직원 3)"

# ---------- 4. 근무 일정 (Asia/Seoul) ----------
# 지난 날짜는 만들지 않는다 (출근 기록이 없어 전부 결근으로 보이므로).
# 오늘은 실행 시각 기준으로 만들어 바로 출근해 볼 수 있게 하고, 내일부터 이번 주 일요일까지는 고정 패턴.

# 서울 시간대는 POSIX 표기(KST-9)로 지정한다. Git Bash의 date는 Asia/Seoul 존 정보가 없어 UTC로 계산한다
export TZ=KST-9
TODAY=$(date +%F)
DOW=$(date +%u) # 1=월 ... 7=일
TODAY_OFFSET=$((DOW - 1))     # 0=월 ... 6=일
MONDAY=$(date -d "$TODAY -$TODAY_OFFSET day" +%F)
day() { date -d "$MONDAY +$1 day" +%F; }
NOW_EPOCH=$(date +%s)
NOW_MINUTE_EPOCH=$((NOW_EPOCH - NOW_EPOCH % 60)) # 일정은 분 단위여야 한다
# 실행 시각 기준 ±분 → "YYYY-MM-DDTHH:mm:00" (서울 기준, 자정을 넘으면 다음 날)
at() { date -d "@$((NOW_MINUTE_EPOCH + $1 * 60))" '+%FT%H:%M:00'; }

created=0
skipped=0
# 근무 길이(분) 기준 법정 최소 휴게시간 (백엔드 LegalBreak, 웹 legalMinimumBreakMinutes와 같은 표)
# 4시간 미만 0분, 4시간 ~ 8시간 30분 미만 30분, 8시간 30분 이상 60분
legal_break() {
  local minutes=$1
  if ((minutes >= 8 * 60 + 30)); then echo 60
  elif ((minutes >= 4 * 60)); then echo 30
  else echo 0
  fi
}

# create_schedule 이메일 시작(YYYY-MM-DDTHH:mm:00) 종료. 휴게시간은 근무 길이로 정한다
create_schedule() {
  local email=$1 start=$2 end=$3
  local minutes=$((($(date -d "${end/T/ }" +%s) - $(date -d "${start/T/ }" +%s)) / 60))
  local rest
  rest=$(legal_break "$minutes")
  call POST "$STORE/schedules" "${TOKEN[$OWNER]}" \
    "{\"memberId\":${MEMBER_ID[$email]},\"startAt\":\"$start\",\"endAt\":\"$end\",\"breakMinutes\":$rest}"
  expect "201 409" "근무 일정 ${NAME[$email]} $start" # 409: 겹침(이미 있음)
  if [[ $STATUS == 201 ]]; then created=$((created + 1)); else skipped=$((skipped + 1)); fi
}

# schedule 이메일 요일(0=월) 시작 종료: 내일 이후 요일만 만든다.
# 종료가 시작과 같거나 이르면 다음 날 종료(야간 근무)
schedule() {
  local email=$1 offset=$2 start=$3 end=$4
  ((offset > TODAY_OFFSET)) || return 0
  local date end_date
  date=$(day "$offset")
  end_date=$date
  if [[ ! $end > $start ]]; then end_date=$(date -d "$date +1 day" +%F); fi
  create_schedule "$email" "${date}T${start}:00" "${end_date}T${end}:00"
}

# 오늘: 실행 시각 기준으로 직원마다 조금씩 다르게 (시작 60분 전부터 출근하면 일정에 연결된다)
create_schedule staff1@hr-reward.local "$(at -30)" "$(at +240)" # 30분 전 시작, 4.5시간 → 지금 출근하면 지각
create_schedule manager@hr-reward.local "$(at -15)" "$(at +285)" # 15분 전 시작, 5시간
create_schedule staff2@hr-reward.local "$(at +10)" "$(at +250)" # 10분 뒤 시작, 4시간 → 지금 출근하면 정상
create_schedule staff3@hr-reward.local "$(at -60)" "$(at +180)" # 1시간 전 시작, 4시간
today_created=$created

# 내일 ~ 이번 주 일요일
for d in 0 1 2 3 4; do
  schedule staff1@hr-reward.local "$d" 09:00 18:00 # 9시간 → 휴게 60분
  schedule manager@hr-reward.local "$d" 10:00 19:00
done
for d in 0 1 2 3 4 5 6; do
  schedule staff2@hr-reward.local "$d" 17:00 22:00 # 5시간 → 휴게 30분
done
schedule staff3@hr-reward.local 1 22:00 06:00 # 화 야간 (수 06:00 종료), 8시간 → 휴게 30분
schedule staff3@hr-reward.local 3 22:00 06:00 # 목 야간
schedule staff3@hr-reward.local 5 10:00 15:00 # 토
echo "근무 일정: 오늘 $today_created건, 내일~$(day 6) $((created - today_created))건 새로 만듦, 겹쳐서 건너뜀 $skipped건"

# ---------- 완료 ----------

cat <<EOF

로컬 테스트 데이터 준비 완료 — 매장 "$STORE_NAME" (id $STORE_ID)
공통 비밀번호: $PASSWORD
  사장님   owner@hr-reward.local
  매니저   manager@hr-reward.local
  직원     staff1@hr-reward.local  (오늘: 30분 전 시작, 이후 평일 09:00~18:00)
  직원     staff2@hr-reward.local  (오늘: 10분 뒤 시작, 이후 매일 17:00~22:00)
  직원     staff3@hr-reward.local  (오늘: 1시간 전 시작, 이후 화·목 야간, 토 오전)
EOF
