# 로컬 시드 스크립트 (⚠️ 로컬 개발 전용)

| 스크립트 | 만드는 것 |
|---|---|
| `seed-local.sh` | 계정 5개(약관 동의·이메일 인증까지, 인증 코드는 Mailpit API에서 읽음), "테스트 카페", 오늘·이번 주 근무 일정 (API로 생성) |
| `seed-history.sh` | 지난달 근무 일정·출퇴근 기록(로컬 MySQL에 직접), 쿠폰 종류 2개, 보상 규칙 2개 |

## 보상 흐름 확인
1. `docker compose up -d && ./gradlew bootRun`
2. `./scripts/seed-local.sh` → `./scripts/seed-history.sh` (확인 질문에 `y`)
3. 사장님(`owner@hr-reward.local` / `Test1234!`)으로 로그인 → 출퇴근 현황 > 근태 마감 > 지난달 마감
4. "보상 대상 N명 · 검토하기" → 박직원: 개근·누적 근무, 최직원: 누적 근무
   (정직원은 결근·실근무 부족, 이매니저는 일정 12회 미만)
5. "N명에게 지급" → 직원 계정의 내 쿠폰에서 확인

API 호출에는 CSRF 헤더(`X-Requested-With: XMLHttpRequest`)가 필요합니다 (없으면 로그인이 403 A012). 두 스크립트의 `call()`이 붙여 보냅니다.

여러 번 실행해도 중복으로 만들지 않습니다. 지난달이 이미 마감됐으면 멈춥니다(마감 취소 후 다시 실행).
