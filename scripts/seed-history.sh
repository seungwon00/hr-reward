#!/usr/bin/env bash
# ============================================================================
#  ⚠️  로컬 개발 전용 — 운영·공유 DB에서 절대 실행하지 말 것
#  출퇴근 API는 "지금" 시각으로만 기록하므로, 보상 흐름(월 마감 → 보상 대상 → 승인)을 화면에서
#  확인하려고 지난달 근무 일정과 출퇴근 기록을 로컬 MySQL(docker)에 직접 넣는다.
# ============================================================================
#
# 만드는 것 ("테스트 카페", seed-local.sh로 만든 계정·매장 기준)
#   API로: 쿠폰 종류 2개(아메리카노 1잔, 식사 1회 제공), 보상 규칙 2개(개근 12회 → 아메리카노 1잔,
#          누적 근무 60시간 → 식사 1회 제공) — 같은 이름이 있으면 그대로 쓴다
#   SQL로: 지난달(서울 기준) 근무 일정과 출퇴근 기록
#     박직원(staff1)   월·수·금 09~18시, 모두 정시          → 개근 + 누적 근무 대상
#     최직원(staff2)   화·목·토 10~19시, 두 번째 날만 지각    → 개근 실패, 누적 근무 대상
#     정직원(staff3)   토·일 10~15시, 세 번째 날 결근         → 둘 다 실패 (실근무 적음)
#     이매니저(manager) 월 10~19시, 모두 정시                 → 개근이지만 일정이 12회 미만
#
# 사용법
#   1) docker compose up -d && ./gradlew bootRun && ./scripts/seed-local.sh
#   2) ./scripts/seed-history.sh            (확인 질문 없이: ./scripts/seed-history.sh --yes)
#   다른 API 주소·MySQL 컨테이너: API_URL=http://... MYSQL_CONTAINER=이름 ./scripts/seed-history.sh
#
# 여러 번 실행해도 된다: 같은 직원의 겹치는 일정이 있으면 건너뛰고, 출근 기록이 이미 있는 일정에는 넣지 않는다.
# 지난달이 이미 근태 마감됐으면 마감된 기록을 바꾸지 않도록 멈춘다 (마감 취소 후 다시 실행).
# 필요한 도구: bash, curl, node, docker

set -euo pipefail

API_URL="${API_URL:-http://127.0.0.1:8080}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-hr-reward-mysql}"
PASSWORD="Test1234!"
STORE_NAME="테스트 카페"
OWNER=owner@hr-reward.local

# 표준입력 JSON에서 JS 식으로 값 꺼내기 (seed-local.sh와 같은 도우미)
json() {
  node -e '
    let d = ""; process.stdin.on("data", c => d += c).on("end", () => {
      const v = (new Function("d", "return d" + process.argv[1]))(JSON.parse(d));
      process.stdout.write(v === undefined || v === null ? "" : String(v));
    });' "$1"
}

# call METHOD PATH [TOKEN] [BODY] → 전역 BODY, STATUS (본문은 파일로 넘겨 Windows에서도 한글이 깨지지 않게)
call() {
  local method=$1 path=$2 token=${3:-} data=${4:-}
  local tmp req
  tmp=$(mktemp)
  req=$(mktemp)
  local args=(-s -o "$tmp" -w '%{http_code}' -X "$method" "$API_URL$path" -H 'Content-Type: application/json; charset=utf-8')
  # CSRF 헤더: AuthCsrfFilter가 auth(login·reissue·logout)와 키오스크 POST에 요구한다 (없으면 403 A012)
  args+=(-H 'X-Requested-With: XMLHttpRequest')
  [[ -n $token ]] && args+=(-H "Authorization: Bearer $token")
  if [[ -n $data ]]; then
    printf '%s' "$data" >"$req"
    args+=(--data-binary "@$req")
  fi
  STATUS=$(curl "${args[@]}") || { rm -f "$tmp" "$req"; echo "API에 연결할 수 없습니다: $API_URL (bootRun 실행 중인지 확인)" >&2; exit 1; }
  BODY=$(cat "$tmp")
  rm -f "$tmp" "$req"
}

expect() {
  if [[ ! " $1 " == *" $STATUS "* ]]; then
    echo "실패: $2 (HTTP $STATUS) $BODY" >&2
    exit 1
  fi
}

# 컨테이너 안의 MySQL 계정(MYSQL_USER 등 compose 환경 변수)으로 표준입력 SQL을 실행한다
mysql_exec() {
  docker exec -i "$MYSQL_CONTAINER" sh -c \
    'MYSQL_PWD="$MYSQL_PASSWORD" mysql --default-character-set=utf8mb4 -N -B -u"$MYSQL_USER" "$MYSQL_DATABASE"'
}

# ---------- 0. 대상 달과 확인 ----------

# 서울 시간대는 POSIX 표기(KST-9)로 지정한다 (Git Bash의 date에는 Asia/Seoul 존 정보가 없다)
export TZ=KST-9
FIRST_THIS_MONTH=$(date +%Y-%m-01)
MONTH_START=$(date -d "$FIRST_THIS_MONTH -1 month" +%F)
MONTH=${MONTH_START:0:7}
DAYS=$(date -d "$FIRST_THIS_MONTH -1 day" +%d)

cat <<EOF
⚠️  로컬 개발 전용 스크립트입니다.
    대상: API $API_URL, MySQL 컨테이너 $MYSQL_CONTAINER
    $MONTH 근무 일정·출퇴근 기록을 DB에 직접 넣고, 쿠폰 종류·보상 규칙을 만듭니다.
EOF
if [[ ${1:-} != --yes ]]; then
  read -r -p "계속할까요? [y/N] " answer
  [[ $answer == y || $answer == Y ]] || { echo "취소했습니다."; exit 0; }
fi
docker exec "$MYSQL_CONTAINER" true 2>/dev/null || { echo "MySQL 컨테이너($MYSQL_CONTAINER)가 실행 중이 아닙니다." >&2; exit 1; }

# ---------- 1. 매장·직원 (seed-local.sh가 만든 것) ----------

call POST /api/v1/auth/login "" "{\"email\":\"$OWNER\",\"password\":\"$PASSWORD\"}"
expect 200 "사장님 로그인 (먼저 ./scripts/seed-local.sh를 실행하세요)"
TOKEN=$(json '.accessToken' <<<"$BODY")

call GET /api/v1/me/stores "$TOKEN"
expect 200 "내 매장 조회"
STORE_ID=$(json ".find(s => s.name === \"$STORE_NAME\" && s.role === \"OWNER\")?.storeId" <<<"$BODY")
[[ -n $STORE_ID ]] || { echo "\"$STORE_NAME\" 매장이 없습니다. 먼저 ./scripts/seed-local.sh를 실행하세요." >&2; exit 1; }
STORE="/api/v1/stores/$STORE_ID"

call GET "$STORE/members?status=ACTIVE" "$TOKEN"
expect 200 "직원 목록"
MEMBERS=$BODY
member_id() {
  local id
  id=$(json ".find(m => m.name === \"$1\")?.memberId" <<<"$MEMBERS")
  [[ -n $id ]] || { echo "근무 중인 직원 \"$1\"이(가) 없습니다. 먼저 ./scripts/seed-local.sh를 실행하세요." >&2; exit 1; }
  echo "$id"
}
STAFF1=$(member_id 박직원)
STAFF2=$(member_id 최직원)
STAFF3=$(member_id 정직원)
MANAGER=$(member_id 이매니저)

# 마감된 달의 기록은 바꾸지 않는다
call GET "$STORE/attendance-closings/$MONTH" "$TOKEN"
expect 200 "$MONTH 마감 상태 조회"
if [[ $(json '.status' <<<"$BODY") == CLOSED ]]; then
  echo "$MONTH는 이미 근태 마감됐습니다. 마감을 취소한 뒤 다시 실행하세요 (보상이 지급된 마감은 취소할 수 없습니다)." >&2
  exit 1
fi

# ---------- 2. 쿠폰 종류·보상 규칙 (API, 이름이 같으면 그대로 사용) ----------

call GET "$STORE/coupon-templates?includeInactive=true" "$TOKEN"
expect 200 "쿠폰 종류 조회"
TEMPLATES=$BODY
AMERICANO=$(json '.find(t => t.name === "아메리카노 1잔")?.templateId' <<<"$TEMPLATES")
if [[ -z $AMERICANO ]]; then
  call POST "$STORE/coupon-templates" "$TOKEN" '{"name":"아메리카노 1잔","description":"매장 아메리카노 1잔 무료 (핫·아이스)","validDays":30}'
  expect 201 "쿠폰 종류 만들기: 아메리카노 1잔"
  AMERICANO=$(json '.templateId' <<<"$BODY")
fi
MEAL=$(json '.find(t => t.name === "식사 1회 제공")?.templateId' <<<"$TEMPLATES")
if [[ -z $MEAL ]]; then
  call POST "$STORE/coupon-templates" "$TOKEN" '{"name":"식사 1회 제공","description":"매장 메뉴 중 식사 1회","validDays":30}'
  expect 201 "쿠폰 종류 만들기: 식사 1회 제공"
  MEAL=$(json '.templateId' <<<"$BODY")
fi

call GET "$STORE/reward-rules" "$TOKEN"
expect 200 "보상 규칙 조회"
RULES=$BODY
if [[ -z $(json '.find(r => r.name === "개근 보상")?.ruleId' <<<"$RULES") ]]; then
  call POST "$STORE/reward-rules" "$TOKEN" \
    "{\"type\":\"PERFECT_ATTENDANCE\",\"name\":\"개근 보상\",\"minScheduleCount\":12,\"couponTemplateId\":$AMERICANO,\"quantity\":1}"
  expect 201 "보상 규칙 만들기: 개근 보상"
fi
if [[ -z $(json '.find(r => r.name === "누적 근무 보상")?.ruleId' <<<"$RULES") ]]; then
  call POST "$STORE/reward-rules" "$TOKEN" \
    "{\"type\":\"WORK_HOURS\",\"name\":\"누적 근무 보상\",\"minWorkHours\":60,\"couponTemplateId\":$MEAL,\"quantity\":1}"
  expect 201 "보상 규칙 만들기: 누적 근무 보상"
fi
echo "쿠폰 종류·보상 규칙 준비 (개근 12회 → 아메리카노 1잔, 누적 60시간 → 식사 1회 제공)"

# ---------- 3. 지난달 일정·출퇴근 기록 (SQL) ----------
# SQL에는 숫자와 날짜만 넣는다 (한글 없음). 모든 쓰기는 한 트랜잭션.
# 일정: 같은 직원의 겹치는 일정이 있으면 건너뛴다 (애플리케이션의 겹침 규칙과 같음)
# 출퇴근: 일정에 연결된 기록이 없을 때만. 지각·조퇴 판정 기준(허용 시간)은 지금 매장 설정을 스냅샷한다

SQL=$(mktemp)
trap 'rm -f "$SQL"' EXIT
{
  echo "START TRANSACTION;"
  echo "SELECT late_grace_minutes, early_leave_grace_minutes INTO @late, @early FROM stores WHERE id = $STORE_ID;"
} >"$SQL"

# shift 직원 날짜 시작 종료 휴게 출근(on|late|absent)
add_shift() {
  local member=$1 date=$2 start=$3 end=$4 rest=$5 mode=$6
  local s="$date $start:00" e="$date $end:00"
  cat >>"$SQL" <<EOF
INSERT INTO work_schedules (store_id, store_member_id, start_at, end_at, break_minutes, created_at, updated_at)
SELECT $STORE_ID, $member, '$s', '$e', $rest, NOW(6), NOW(6) FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM work_schedules
                  WHERE store_member_id = $member AND start_at < '$e' AND end_at > '$s');
EOF
  [[ $mode == absent ]] && return
  # 정시: 5분 일찍 출근 / 지각: 허용 시간 + 10분 늦게 출근. 퇴근은 종료 시각
  local clock_in="DATE_SUB('$s', INTERVAL 5 MINUTE)"
  [[ $mode == late ]] && clock_in="DATE_ADD('$s', INTERVAL @late + 10 MINUTE)"
  cat >>"$SQL" <<EOF
INSERT INTO attendance_records (store_id, store_member_id, schedule_id, clock_in_at, clock_out_at,
                                late_grace_minutes, early_leave_grace_minutes, created_at, updated_at)
SELECT $STORE_ID, $member, s.id, $clock_in, '$e', @late, @early, NOW(6), NOW(6)
FROM work_schedules s
WHERE s.store_member_id = $member AND s.start_at = '$s'
  AND NOT EXISTS (SELECT 1 FROM attendance_records r WHERE r.schedule_id = s.id);
EOF
}

staff2_count=0
staff3_count=0
for ((i = 0; i < 10#$DAYS; i++)); do
  date=$(date -d "$MONTH_START +$i day" +%F)
  dow=$(date -d "$date" +%u) # 1=월 ... 7=일
  case $dow in
    1 | 3 | 5) add_shift "$STAFF1" "$date" 09:00 18:00 60 on ;; # 9시간 → 휴게 60분
  esac
  case $dow in
    2 | 4 | 6)
      staff2_count=$((staff2_count + 1))
      add_shift "$STAFF2" "$date" 10:00 19:00 60 "$([[ $staff2_count == 2 ]] && echo late || echo on)" ;;
  esac
  case $dow in
    6 | 7)
      staff3_count=$((staff3_count + 1))
      add_shift "$STAFF3" "$date" 10:00 15:00 30 "$([[ $staff3_count == 3 ]] && echo absent || echo on)" ;; # 5시간 → 30분
  esac
  [[ $dow == 1 ]] && add_shift "$MANAGER" "$date" 10:00 19:00 60 on
done

# 결과: 직원별 일정 수 / 출근 기록 수
cat >>"$SQL" <<EOF
COMMIT;
SELECT s.store_member_id, COUNT(*), COUNT(r.id)
FROM work_schedules s LEFT JOIN attendance_records r ON r.schedule_id = s.id
WHERE s.store_id = $STORE_ID AND s.start_at >= '$MONTH_START' AND s.start_at < '$FIRST_THIS_MONTH'
  AND s.store_member_id IN ($STAFF1, $STAFF2, $STAFF3, $MANAGER)
GROUP BY s.store_member_id ORDER BY s.store_member_id;
EOF

RESULT=$(mysql_exec <"$SQL")

declare -A LABEL=([$STAFF1]="박직원(staff1)  " [$STAFF2]="최직원(staff2)  " [$STAFF3]="정직원(staff3)  " [$MANAGER]="이매니저(manager)")
echo
echo "$MONTH 근무 기록 (일정 / 출근 기록)"
while read -r member schedules records; do
  [[ -n $member ]] && echo "  ${LABEL[$member]}  일정 ${schedules}회 / 출근 ${records}회"
done <<<"$RESULT"

cat <<EOF

다음 순서로 보상 흐름을 확인하세요 (사장님 owner@hr-reward.local / $PASSWORD):
  1) 출퇴근 현황 > 근태 마감 > $MONTH 선택 > 마감하기
  2) "보상 대상 N명 · 검토하기" → 박직원: 개근·누적 근무, 최직원: 누적 근무
     (정직원은 결근·실근무 부족, 이매니저는 일정 12회 미만이라 대상이 아님)
  3) "N명에게 지급" → 직원 계정의 내 쿠폰에서 확인
EOF
