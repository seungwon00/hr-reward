# UI 개편 설계 (메뉴 1단 · 공통 틀 · 일러스트 · 쿠폰 아이콘 · 랜딩 분리)

> 상태: 초안 (구현 전). 이 문서는 코드를 바꾸지 않는다. 구현은 12장의 PR 1~3에서 한다.
> 기준 커밋: `cb4f424` (PR #66 머지 후 main)

## 0. 요약

- **문제**: 기능은 많아졌는데 화면이 밋밋하고 읽기 어렵다. 메뉴도 2단으로 섞여 있어 원하는 기능을 찾기 어렵다.
  예: 학원에서 학생 교환 쿠폰 사용 처리가 "강사 관리 > 쿠폰 관리" 안에 있다(`web/src/lib/storeNav.ts`의 `STAFF_SECTIONS`와 `secondary`).
- **목표**: 보기 좋고, 한눈에 읽히고, 원하는 기능을 바로 찾는 화면.
- **방법**
  1. 메뉴를 1단으로 정리하고 역할별로 고정한다.
  2. 공통 페이지 틀을 만든다: 헤더, 섹션 카드, 빈 화면, 메시지 위치.
  3. 저작권 문제가 없는 일러스트·아이콘을 넣는다.
  4. 쿠폰 종류에 아이콘을 고르는 기능을 넣는다.
  5. 랜딩을 매장용과 학원용으로 나눈다.
- **범위 밖**: 기능·API 동작 변경. 예외는 `coupon_templates.icon_key` 필드 추가 하나뿐(6장).
  새 화면도 기존 API만 조합한다.

---

## 1. 현재 화면 진단

### 1.1 공통 문제 (모든 로그인 화면)

| # | 문제 | 지금 모습 (근거) | 영향 |
|---|---|---|---|
| C1 | 제목이 약하고 메뉴가 설명 자리에 있음 | `AppShell`이 `<h1 className="text-4xl font-light">`에 매장 이름을 넣고, `description` 자리에 `StoreNav`를 넣음 | 지금 어느 화면인지(근무표인지 쿠폰인지) 제목으로 알 수 없음 |
| C2 | 2단 메뉴 | 학원 원장·실장이 "강사 관리"에 들어가면 아랫줄에 근무표·출퇴근·급여·쿠폰·내 근무 탭이 나옴 | 학생 쿠폰 처리처럼 강사와 상관없는 일이 강사 메뉴 아래에 숨음 |
| C3 | 패널을 세로로 쌓기만 함 | `StoreManagePage`는 패널 6개, `AcademyPointsPage`는 4개를 순서대로 나열 | 길게 내려야 하고, 자주 쓰는 것과 가끔 쓰는 설정이 섞임 |
| C4 | 빈 화면 안내가 회색 문장 한 줄 | "…없어요" 문장이 26개 파일에 31번 나옴. 다음 행동 버튼이 없음 | 처음 쓰는 사장님·원장님이 무엇부터 할지 모름 |
| C5 | 성공·오류 메시지 위치가 제각각 | 패널마다 `notice`/`FormError`를 위·중간·아래에 둠 | 눌렀는데 됐는지 놓침 |
| C6 | 로딩이 글자뿐 | "불러오는 중..." `<p>` | 화면이 깜빡이고 자리가 밀림 |
| C7 | 숫자 강조 규칙 없음 | 금액·포인트·횟수를 화면마다 다르게 표시. `tabular-nums`도 일부만 씀 | 핵심 숫자가 눈에 안 띔 |
| C8 | 모바일 메뉴가 줄바꿈됨 | `StoreNav` 가로 링크가 `flex-wrap` | 375px 폭에서 두세 줄이 되어 본문이 밀림 |
| C9 | 다크 모드 | `.dark` 변수는 있음(`index.css`)지만 켜는 방법이 없고, 색을 직접 지정한 곳(`text-violet-700 dark:…`)이 섞여 있음 | 일러스트를 넣으면 대비 문제가 생기기 쉬움 |

### 1.2 매장(STORE) 화면 — 사장님·매니저

| 페이지 | URL | 주요 목적 | 문제점 |
|---|---|---|---|
| WorkPage | `/stores/:id/work` | 내 근무 일정·기록(달력/목록), 출퇴근 버튼 | 매니저에게는 "내 근무"인데 메뉴 이름은 "근무"라 헷갈림. 출퇴근 버튼보다 달력이 먼저 보임 |
| SchedulePage | `/stores/:id/schedules` | 근무표 작성(1주/2주/이번 달), 주휴 대상 표시, 근무 교대 | 783줄 한 화면. 표가 모바일에서 가로 스크롤만 됨. 주휴 설명이 `title` 툴팁에만 있음(모바일에서 안 보임) |
| AttendancePage | `/stores/:id/attendance` | 오늘 출근 현황, 수정 승인 대기, 근태 마감 | 탭 3개가 성격이 다름(오늘 보기 / 결재 / 월말 작업). 승인 대기 건수를 탭에 들어가야 알 수 있음 |
| CouponPage | `/stores/:id/coupons` | 지급 내역·코드 사용 처리, 쿠폰 지급, 쿠폰 종류, 보상 규칙, (매니저) 내 쿠폰 | 탭 5개로 과밀. 가장 자주 하는 "코드 사용 처리"가 지급 내역 탭 안에 있음. 쿠폰 종류에 그림이 없어 구분이 어려움 |
| PayrollPage | `/stores/:id/payroll` | (사장님) 인건비·명세서, (매니저) 내 임금명세서 | 같은 메뉴 이름("급여"/"내 명세서")이 역할에 따라 바뀜. 인건비 합계 숫자가 강조되지 않음 |
| PayStatementPage | `/stores/:id/payroll/statements/:sid` | 임금명세서 보기·인쇄 | 법정 문구라 꾸미지 않음(10장). 헤더만 공통 틀로 |
| StoreManagePage | `/stores/:id/manage` | 초대 코드, 구성원, 근태 설정, 급여 설정 | 패널 6개를 세로로 쌓음. "관리"라는 이름으로는 설정인지 사람 관리인지 모름 |

### 1.3 학원(ACADEMY) 화면 — 원장·실장

| 페이지 | URL | 주요 목적 | 문제점 |
|---|---|---|---|
| AcademyTodayPage | `/stores/:id/today` | 오늘 출석 보드, 태블릿 안내 | 태블릿 안내(`KioskHint`)가 매일 큰 자리를 차지함. 출석·미출석 숫자 요약이 없음 |
| StudentsPage | `/stores/:id/students` | 학생 목록·등록·상세(PIN, 퇴원, 동의 기록, 출석) | 목록과 상세가 위아래로 붙어 학생이 많으면 상세를 찾으러 스크롤해야 함. 학생이 없을 때 "등록" 버튼으로 이어 주지 않음 |
| ClassesPage | `/stores/:id/classes` | 반·시간표 편집, 휴원일 | 시간표가 목록 형태라 한 주를 한눈에 보기 어려움 |
| AcademyPointsPage | `/stores/:id/points` | 학생 포인트·교환, 보상 규칙, 교환 상품, 학생 월 마감 | 패널 4개를 세로로 나열. 학생 교환 쿠폰 **사용 처리**는 여기 없고 쿠폰 화면(강사 관리 아래)에 있음 |
| ConsentFormPage | `/stores/:id/consent-form` | 보호자 동의서 인쇄 | 법정 문구라 꾸미지 않음. 메뉴에 없어서 학생 등록 화면 링크로만 들어감 |
| MyClassesPage | `/stores/:id/my-classes` | (강사) 담당 반 학생 조회 | 빈 화면 안내만 있음 |
| (공용) Coupon/Schedule/Attendance/Payroll/Work | 위와 같음 | 강사 근무·급여·쿠폰 | "강사 관리" 2단 메뉴 아래에 있음(C2) |

### 1.4 직원·강사 화면

| 페이지 | URL | 주요 목적 | 문제점 |
|---|---|---|---|
| WorkPage | `/stores/:id/work` | 출퇴근 버튼, 내 일정, 내 기록 | 첫 화면인데 오늘 할 일(출근 버튼, 다음 근무)이 눈에 덜 띔 |
| CouponPage (MyCoupons) | `/stores/:id/coupons` | 내 쿠폰함(사용 가능/사용/만료) | 쿠폰 카드에 그림이 없어 "음료 1잔"과 "식사권"이 똑같이 보임 |
| PayrollPage (내 명세서) | `/stores/:id/payroll` | 내 임금명세서 목록 | 이번 달 예상·확정 금액 강조가 약함 |
| MyClassesPage | `/stores/:id/my-classes` | (강사) 담당 반 | 위와 같음 |
| SchedulePage (교대 요청) | `/stores/:id/schedules` | — | 직원은 메뉴에 없음. 교대 요청은 근무 화면에서 함 |

### 1.5 계정·공통 화면

| 페이지 | URL | 주요 목적 | 문제점 |
|---|---|---|---|
| StoreSelectPage | `/stores` | 내 일터 카드 목록, 퇴사한 곳 | 카드마다 링크가 4~6개 나열됨(사실상 메뉴 복제). 학원 카드 링크와 상단 메뉴가 따로 관리됨(`AcademyCardLinks` vs `storeNav`) |
| StoreCreatePage | `/stores/new` | 매장·학원 만들기 | 종류 고르기(알바 매장/학원)에 그림이 없음 |
| StoreJoinPage | `/stores/join` | 초대 코드로 가입 | 가입 뒤 "승인 대기" 상태 안내가 약함 |
| Login / SignUp / ForgotPassword / ResetPassword / VerifyEmail | `/login` 등 | 계정 | 비교적 정리돼 있음. 공통 틀 영향은 작음 |
| TermsPage / PrivacyPage | `/terms`, `/privacy` | 약관·개인정보 동의 | 법정 문구라 꾸미지 않음 |

### 1.6 태블릿

| 페이지 | URL | 주요 목적 | 문제점 |
|---|---|---|---|
| KioskPage | `/kiosk` | 학원 입구에서 PIN으로 등원·하원, 결과 화면에 포인트·"간식까지 N번" | 큰 글씨는 이미 잘 돼 있음(`text-3xl`~`text-7xl`). 성공 화면이 글자뿐이라 아이가 결과를 바로 알아보기 어려움. `+N점!`은 이미 `motion-safe` 애니메이션(500ms) |

### 1.7 랜딩

| 페이지 | URL | 주요 목적 | 문제점 |
|---|---|---|---|
| LandingPage | `/` (`?for=academy`) | 서비스 소개, 업종 탭, 기능, 요금, FAQ | 684줄 한 파일에 매장·학원 내용을 `content` 객체로 나눠 담음. 예시 화면(`components/landing/previews.tsx`)이 표 위주라 밋밋함. **학원 탭이 이미 출시된 "태블릿 출석 체크"·"출석 포인트 보상"을 아직 "준비 중"으로 보여 줌**(`upcoming`). 실제와 다르므로 가장 먼저 고쳐야 함. 준비 중이 맞는 것은 "학부모 조회"뿐 |

---

## 2. 메뉴 구조(IA) 재설계

### 2.1 원칙

1. **1단 메뉴 = 페이지.** 메뉴를 누르면 URL 하나로 간다. 아래 줄 메뉴(`storeNav().secondary`)는 없앤다.
2. **페이지 안 탭은 같은 대상을 다르게 볼 때만 쓴다.** 예: 근무표 1주/2주/월. 탭 상태는 `?tab=`으로 URL에 남겨 새로고침·공유해도 유지한다.
3. **하는 일 기준으로 묶는다.** 사람(강사) 기준으로 묶지 않는다. 학생 쿠폰 처리는 "포인트·쿠폰"에 둔다.
4. **역할별로 메뉴를 고정한다.** 같은 메뉴 자리에 역할마다 다른 이름이 오지 않게 한다. 지금은 "급여"와 "내 명세서"가 같은 자리를 바꿔 씀.
5. **매장 선택 카드는 메뉴를 복제하지 않는다.** 카드에는 "들어가기" + 배지(승인 대기, 사용 가능 쿠폰)만 둔다. 메뉴 정의는 `storeNav.ts` 한 곳에만 둔다.

### 2.2 역할별 메뉴 (제안)

**학원**

| 순서 | 원장 (OWNER) | 실장 (MANAGER) | 강사 (EMPLOYEE) |
|---|---|---|---|
| 1 | 오늘 `today` | 오늘 `today` | 내 근무 `work` |
| 2 | 학생 `students` | 학생 `students` | 담당 반 `my-classes` |
| 3 | 반·시간표 `classes` | 반·시간표 `classes` | 내 쿠폰 `coupons` |
| 4 | 포인트·쿠폰 `points` | 포인트·쿠폰 `points` | 내 명세서 `payroll` |
| 5 | 강사 `schedules` | 강사 `schedules` | — |
| 6 | 설정 `manage` | 설정 `manage` | — |

- **포인트·쿠폰** 페이지 안 탭: 학생 포인트 / 쿠폰 사용 처리(학생 교환 쿠폰 코드 입력·지급 내역 중 학생) / 교환 상품 / 보상 규칙 / 월 마감
- **강사** 페이지 안 탭: 근무표 / 출퇴근 / 급여(원장) 또는 내 명세서(실장) / 강사 쿠폰(강사에게 주는 쿠폰: 지급·종류·보상 규칙) / 내 근무(실장만)
  - 탭마다 기존 URL(`schedules`, `attendance`, `payroll`, `coupons`, `work`)을 그대로 쓰고, 탭 줄은 이 페이지들의 공통 헤더 아래에 둔다. 2단 메뉴처럼 보이지 않게 메뉴 줄이 아니라 페이지 안 탭 모양으로 그린다.
- 명칭: "학원 관리"·"강사 관리" 대신 **설정**·**강사**를 쓴다.

**알바 매장**

| 순서 | 사장님 (OWNER) | 매니저 (MANAGER) | 직원 (EMPLOYEE) |
|---|---|---|---|
| 1 | 오늘 | 오늘 | 내 근무 `work` |
| 2 | 근무표 `schedules` | 근무표 `schedules` | 내 쿠폰 `coupons` |
| 3 | 출퇴근 `attendance` | 출퇴근 `attendance` | 내 명세서 `payroll` |
| 4 | 급여 `payroll` | 쿠폰 `coupons` | — |
| 5 | 쿠폰 `coupons` | 내 근무·명세서 `work` | — |
| 6 | 설정 `manage` | 설정 `manage` | — |

- **오늘**: 오늘 근무자, 출근·지각·미출근 숫자, 승인 대기 건수, (매니저) 내 출퇴근 버튼. 기존 API(출퇴근 현황·수정 대기·내 근무)만 조합한다.
  새 페이지로 할지, 출퇴근의 "오늘" 탭을 첫 화면으로 쓸지는 **결정 필요 D2**.
- 매니저의 "내 근무·명세서"는 `work` 페이지 안 탭(일정·기록 / 명세서)으로 묶는다. 매니저는 메뉴 6개를 넘기지 않는다.
- **쿠폰** 페이지 탭 순서: 사용 처리(코드 입력 + 지급 내역) / 지급 / 쿠폰 종류 / 보상 규칙 / (매니저) 내 쿠폰

### 2.3 모바일 내비게이션: 하단 탭 (추천)

| 기준 | 하단 탭 | 햄버거 |
|---|---|---|
| 한 손 조작 | 엄지 닿는 곳 | 왼쪽 위, 손 닿기 어려움 |
| 발견 쉬움 | 4개가 항상 보임 | 열기 전에는 아무것도 안 보임 |
| 매장 현장(카운터에서 코드 처리) | 쿠폰 탭 바로 누름 | 두 번 눌러야 함 |
| 메뉴 6개 | 4개 + "더보기" 시트 필요 | 제한 없음 |

**하단 탭**을 고른다. 역할별 자주 쓰는 4개를 앞에 두고, 나머지는 "더보기" 시트에 넣는다. 시트는 기존 `web/src/components/ui/sheet.tsx`(radix Dialog)를 재사용한다.
- `md`(768px) 이상: 상단 가로 메뉴(지금 자리)
- `md` 미만: 하단 고정 탭(높이 56px + `env(safe-area-inset-bottom)`). 본문에 같은 높이만큼 아래 여백을 둔다.
- 앞 4개 + 더보기
  - 학원 원장·실장: 오늘·학생·포인트·쿠폰·더보기(반·시간표, 강사, 설정)
  - 매장 사장님: 오늘·근무표·출퇴근·쿠폰·더보기(급여, 설정)
  - 직원·강사: 메뉴가 4개 이하라 더보기 없음
- 태블릿(`/kiosk`)과 인쇄(명세서·동의서)에서는 숨긴다(`print:hidden`).

### 2.4 URL

기존 앱 URL은 **모두 유지**한다. 메뉴 묶음만 바뀌고, 경로는 그대로다.

| 기존 | 새 위치 | 처리 |
|---|---|---|
| `/?for=academy` | `/academy` | 리다이렉트(`replace`) |
| `/?for=store` | `/store` | 리다이렉트(`replace`) |
| `/` | `/` (짧은 소개 + 고르기) | 그대로 |
| `/stores/:id/today` | 학원: 그대로. 매장: D2에서 새 페이지를 고르면 매장에도 연다 | 경로 유지 |
| 학원 `/stores/:id/coupons` (학생 쿠폰 처리) | `/stores/:id/points?tab=coupons` | 쿠폰 화면은 그대로 두고, 학생 쿠폰은 포인트·쿠폰에서도 처리(D3) |
| `/home` | `/stores` | 이미 리다이렉트 중, 유지 |

내부 링크 문구도 바꾼다. 예: `KioskHint`의 "학원 관리 → 출석 태블릿" → "설정 → 출석 태블릿"

---

## 3. 공통 페이지 틀

새 컴포넌트는 `web/src/components/ui/`에 둔다. 기존 `AppShell`·`Panel`은 단계적으로 바꾼다(12장).

### 3.1 페이지 헤더 `PageHeader`

```
[매장 이름 · 작게]                         
근무표                         [＋ 근무 추가]   ← 주요 버튼 1개
이번 주 근무와 주휴 대상을 확인해요.             ← 한 줄 설명
```

- 제목은 **화면 이름**(근무표, 학생…)이다. 매장 이름은 그 위에 작은 글씨(`text-sm text-muted-foreground`)로 둔다.
- 설명은 한 줄로 쓴다. 더 긴 안내는 본문 안내 상자에 둔다.
- 주요 버튼은 최대 1개(`buttonStyles.primary`)다. 나머지 동작은 각 섹션 안에 둔다.
- 메뉴(`StoreNav`)는 헤더에 넣지 않는다. 메뉴는 2.3의 위치에 둔다.

### 3.2 섹션 카드 `Section`

- 기존 `Panel`과 같은 역할이다. 모양은 `rounded-2xl border bg-card p-5 md:p-6`.
- 구성: 제목(`text-lg font-semibold`) + 선택 설명 + 오른쪽 보조 동작(버튼·탭) + 본문
- 접을 수 있는 섹션(설정 화면): 기존 `components/ui/accordion.tsx`를 재사용한다.
- 설정 화면(`manage`)은 섹션을 **자주 쓰는 순서**로 둔다: 초대·구성원 → 근태 → 급여 → 학원 설정·태블릿. 왼쪽에 섹션 목차를 둔다(데스크톱만).

### 3.3 간격·글자 크기

| 단계 | 쓰임 | Tailwind |
|---|---|---|
| 간격 S | 한 줄 안 요소 | `gap-2` |
| 간격 M | 섹션 안 블록 | `gap-4` |
| 간격 L | 섹션 사이 | `gap-6` (모바일) / `gap-8` (데스크톱) |

| 단계 | 쓰임 | 클래스 |
|---|---|---|
| Display | 핵심 숫자(오늘 출근 8명, 포인트 1,200점) | `text-3xl font-bold tabular-nums` |
| H1 | 페이지 제목 | `text-2xl md:text-3xl font-semibold tracking-tight` |
| H2 | 섹션 제목 | `text-lg font-semibold` |
| Body | 본문 | `text-sm md:text-base` |
| Caption | 보조 설명·시각 | `text-xs text-muted-foreground` |

지금의 `text-4xl font-light` 제목은 H1으로 바꾼다.

### 3.4 숫자 강조 `Stat`

- `숫자(굵게, tabular-nums) + 단위(작게, muted)`. 예: **1,200**<small>점</small>, **8**<small>명</small>, **2,150,000**<small>원</small>
- 화면 위쪽 요약 줄에 2~4개를 둔다. 예: 오늘 화면 = 출근 / 지각 / 미출근 / 승인 대기
- 음수·주의 값은 색과 함께 기호나 글자도 보인다(`−50점`, "주의"). 색만으로 구분하지 않는다.
- 금액은 지금처럼 서버의 BigDecimal 값을 표시만 한다. 계산하지 않는다.

### 3.5 표 → 모바일 카드 목록

- `md` 미만에서는 `<table>` 대신 카드 목록(`<ul>`)으로 그린다. 같은 데이터를 쓰고 컴포넌트 하나에서 분기한다.
- 열마다 우선순위를 정한다.
  - 1순위: 카드 제목(이름)
  - 2순위: 카드 오른쪽 숫자(금액·포인트)
  - 3순위: 보조 줄(날짜·상태)
  - 4순위: 상세 펼침
- 적용 대상: 근무표(주간), 근태 마감 요약, 학생 월 마감 요약(`ClosingSummaryTable`), 인건비, 학생 목록
- 예외: 임금명세서·동의서 인쇄 화면은 표를 유지한다(법정 양식).

### 3.6 빈 화면 `EmptyState`

```
   [작은 일러스트 96px]
   아직 학생이 없어요
   학생을 등록하면 PIN이 발급되고 태블릿으로 출석할 수 있어요.
   [학생 등록]                 ← 다음 행동 (권한 있을 때만)
```

- 구성: 일러스트(`aria-hidden`) + 제목 1줄 + 설명 1줄 + 버튼 0~1개
- 권한이 없으면 버튼 대신 "원장님께 요청하세요" 같은 안내를 쓴다.
- 1.1 C4의 31곳을 PR 3에서 바꾼다. 필터 결과가 없는 경우("이 조건의 쿠폰이 없어요")는 일러스트 없이 한 줄만 쓴다.

### 3.7 로딩

- "불러오는 중..." 글자 대신 자리 맞춤 스켈레톤(`animate-pulse` 회색 블록)을 쓴다. `motion-reduce:animate-none`.
- 화면 읽기 프로그램용으로 `aria-busy="true"`와 숨은 "불러오는 중"을 둔다.

### 3.8 성공·오류 메시지 위치

| 종류 | 위치 | 모양 |
|---|---|---|
| 동작 성공 (저장했어요, 사용 처리했어요) | **누른 섹션의 맨 위** `role="status"` | 초록/보라 상자, 5초 뒤 흐려짐(내용은 남김) |
| 입력 오류 | 해당 입력칸 바로 아래 + 폼 맨 위 요약(`FormError`) | 빨간 글씨 |
| 화면 전체 오류(불러오기 실패, 권한) | 페이지 헤더 바로 아래 | 빨간 상자 + 다시 시도 버튼 |
| 되돌릴 수 없는 확인 | 기존 `useConfirm`/`usePrompt` 다이얼로그 | 그대로 (`no-alert` 유지) |

화면 위에 잠깐 뜨는 토스트는 쓰지 않는다. 결과 옆에 남는 메시지가 놓치기 어렵기 때문이다. 쿠폰 사용 처리의 "○○ 님의 …" 큰 이름 표시(`usedNotice`)는 이 규칙의 좋은 예라 그대로 둔다.

### 3.9 다크 모드

- 색은 `index.css`의 CSS 변수(`--background`, `--foreground`, `--muted` …)만 쓴다. 새 코드에는 `text-violet-700 dark:text-violet-300` 같은 직접 지정을 늘리지 않는다. 강조색 변수(`--accent-strong` 등)를 PR 1에서 추가한다.
- 일러스트는 `currentColor` + CSS 변수로 칠해 라이트/다크를 자동으로 맞춘다(4.4).
- 켜는 방법: 지금은 `.dark` 클래스를 켜는 코드가 없다. 시스템 설정을 따를지, 전환 버튼을 둘지는 **결정 필요 D7**.
- 대비: 본문 4.5:1, 큰 글씨·아이콘 3:1 이상. PR마다 라이트·다크 둘 다 확인한다(12장 체크리스트).

---

## 4. 그림 (일러스트·아이콘)

### 4.1 출처 규칙

| 종류 | 출처 | 라이선스 |
|---|---|---|
| UI 아이콘 | `lucide-react` (이미 의존성) | ISC (`node_modules/lucide-react/LICENSE`) |
| 빈 화면·랜딩·태블릿 일러스트 | **직접 그린 단순 SVG** (선 + 면 2~3색) | 이 저장소의 라이선스 |
| 외부 일러스트 세트 (쓰는 경우) | 라이선스가 명확한 것만 | 파일 머리 주석과 `docs/design/ui-refresh.md` 13장에 이름·URL·라이선스 기록 |

- 금지: 실존 캐릭터, 브랜드 로고(배달 앱, 카드사, 편의점 등), 출처 불명 이미지, AI 생성 이미지 중 특정 작가 화풍을 흉내 낸 것
- 상품권 아이콘도 실제 브랜드 상품권 모양을 쓰지 않는다. 일반 카드·봉투 모양으로 그린다.

### 4.2 넣을 위치

| 위치 | 그림 | 의미/장식 |
|---|---|---|
| 빈 화면 (`EmptyState`) | 화면별 소품: 빈 달력(근무표), 빈 출석부(학생), 빈 쿠폰함, 빈 영수증(명세서), 빈 시간표(반) | 장식 → `aria-hidden` |
| 랜딩 `/` 고르기 | 가게 카운터 / 교실 칠판 두 장면 | 장식 (버튼 글자가 의미를 전함) |
| 랜딩 `/store`, `/academy` | 휴대폰·태블릿 목업(실제 화면을 단순화한 SVG), 기능별 작은 그림 | 장식. 목업 안 글자는 `aria-hidden`, 설명은 본문 글자로 |
| 태블릿 등원 성공 | 큰 체크 + 반짝임, 하원은 손 흔드는 손 모양 | **의미** → `role="img"` + `aria-label="등원 완료"`. 결과 문장은 글자로도 보여 줌 |
| 태블릿 포인트 | 쿠폰·별 아이콘 + "+N점!" | 장식 (숫자가 의미) |
| 쿠폰 카드 (직원 쿠폰함, 학생 교환 쿠폰) | 쿠폰 종류 아이콘(6장) | 장식 (쿠폰 이름이 의미) |
| 매장·학원 만들기 종류 선택 | 가게 / 학교 아이콘 | 장식 |
| 오류·권한 없음·서버 연결 안 됨 | 끊어진 플러그 등 | 장식 |

넣지 않는 곳: 임금명세서, 보호자 동의서, 약관·개인정보 화면, 인쇄물

### 4.3 접근성

- 장식용 그림: `aria-hidden="true"` + `focusable="false"`. 글자로 이미 전달되는 내용이다.
- 의미 있는 그림: `<svg role="img" aria-label="…">` 또는 `<img alt="…">`
- 그림만으로 상태를 전하지 않는다. 항상 글자가 함께 있다.
- 애니메이션은 `motion-safe:` 접두사로만 넣는다(10장).

### 4.4 용량·구현

- 일러스트는 **인라인 SVG React 컴포넌트**(`web/src/components/illustrations/*.tsx`)로 만든다. 1개 ≤ 4KB, viewBox 정수, 경로 단순화(svgo).
- 색: `fill="currentColor"` + `className="text-violet-500/…"`, 보조색은 `var(--muted)` 계열
- 랜딩 목업처럼 큰 그림은 `/landing/*.svg` 정적 파일(≤ 30KB)로 두고 `<img loading="lazy">`로 넣는다.
- 예산: 앱 JS 번들 증가 ≤ 30KB(gzip). PR 1에서 `npm run build` 출력 크기를 PR 본문에 적는다.

---

## 5. (참고) 기존 컴포넌트 재사용

| 필요 | 재사용 | 위치 |
|---|---|---|
| 더보기 시트, 하단 시트 | `Sheet` | `web/src/components/ui/sheet.tsx` |
| 접는 섹션 | `Accordion` | `web/src/components/ui/accordion.tsx` |
| 확인·입력 다이얼로그 | `useConfirm`, `usePrompt` | `web/src/lib/useConfirm.tsx`, `web/src/lib/usePrompt.tsx` |
| 화면 용어(매장/학원, 직원/강사) | `useOrgTerms`, `termsFor`, `josa` | `web/src/lib/orgTerms.ts` |
| 메뉴 정의 | `storeNav`, `homePathOf` | `web/src/lib/storeNav.ts` (`secondary` 제거, 하단 탭용 `priority` 추가) |
| 버튼 모양 | `buttonStyles` | `web/src/components/ui/button-styles.ts` |
| 권한 판단 | `canManageStore`, `canUseWork` | `web/src/lib/storeRole.ts` |

---

## 6. 쿠폰 종류·교환 상품 아이콘

### 6.1 데이터

- 요청서의 `coupon_types`는 실제 테이블 **`coupon_templates`**(V6)를 가리킨다. 교환 상품(`point_exchange_items`)은 쿠폰 종류를 참조하므로 따로 컬럼을 두지 않고 쿠폰 종류의 아이콘을 쓴다.

| 테이블.컬럼 | 타입 | 설명 |
|---|---|---|
| coupon_templates.icon_key | VARCHAR(30) NULL | 허용 목록 키. NULL이면 기본 쿠폰 아이콘 |

- 서버
  - `coupon/domain/CouponIcon` enum으로 허용 목록을 둔다.
  - `CouponTemplateRequest.iconKey`는 선택값이다. 목록 밖 값이면 400(`INVALID_INPUT`).
  - 엔티티 `CouponTemplate.changeIcon(CouponIcon)` 도메인 메서드를 둔다(@Setter 금지 규칙).
  - 응답(`CouponTemplateResponse`, `ExchangeItemResponse`, `CouponResponse`)에 `iconKey`를 추가한다. 쿠폰은 발급 시점 스냅샷을 하지 않고 종류의 현재 아이콘을 따른다. 아이콘은 법적 의미가 없는 표시용이기 때문이다.
- DB에 CHECK 제약은 두지 않는다. 목록이 늘 때마다 마이그레이션이 필요해지기 때문이다. 서버 enum이 검증한다.
- 기존 API 호환: `iconKey`를 보내지 않으면 지금과 똑같이 동작한다(NULL).

### 6.2 마이그레이션 번호

- 지금 적용된 마지막 번호는 **V20**이다(`V17`은 비어 있음). 설계상 예약은 다음과 같다.
  - V21: 보호자(`docs/design/academy.md` 3.6)
  - GPS(PR 2): 원래 V17이었지만 "머지 시점의 다음 빈 번호"를 쓰기로 함
- 규칙: **머지 순서 기준으로 작업 시점의 다음 빈 번호**를 쓴다. 보호자 V21을 건너뛰어야 하므로 이 작업은 **V22 이상**이다.
- 주의: Flyway는 이미 적용된 번호보다 작은 새 버전을 거부한다(`outOfOrder` 꺼짐). 아이콘(V22)이 보호자(V21)보다 **먼저** 머지되면 보호자 PR이 V21을 쓸 수 없다. 머지 순서는 **결정 필요 D5**.
- 테스트: 기존 관례대로 `V{n}MigrationTest`(컬럼 존재·NULL 허용·기존 행 NULL) + `EntitySchemaTest` 통과

### 6.3 아이콘 목록 (26개)

lucide 이름은 후보다. **PR 3에서 설치된 `lucide-react` 버전에 실제로 있는지 확인**한다(이 문서를 쓰는 동안 `node_modules`는 읽지 못했다). 없으면 직접 그린 SVG로 바꾼다.

| key | 화면 이름 | lucide 후보 | 주 사용처 |
|---|---|---|---|
| SNACK | 간식 | Cookie | 학원·매장 |
| CANDY | 사탕·젤리 | Candy | 학원 |
| ICE_CREAM | 아이스크림 | IceCreamCone | 공통 |
| DRINK | 음료 | CupSoda | 공통 |
| COFFEE | 커피 | Coffee | 매장 |
| MILK | 우유·주스 | Milk | 학원 |
| BREAD | 빵 | Croissant | 공통 |
| SANDWICH | 샌드위치·김밥 | Sandwich | 공통 |
| PIZZA | 피자 파티 | Pizza | 공통 |
| MEAL | 식사 | Utensils | 매장 |
| FRUIT | 과일 | Apple | 학원 |
| STATIONERY | 문구 | Pencil | 학원 |
| NOTEBOOK | 공책 | NotebookPen | 학원 |
| BOOK | 책 | BookOpen | 학원 |
| STICKER | 칭찬 스티커 | Sticker | 학원 |
| GAME_TIME | 게임 시간 | Gamepad2 | 학원 |
| PUZZLE | 보드게임·퍼즐 | Puzzle | 학원 |
| MUSIC | 음악 시간 | Music | 학원 |
| ART | 그리기 | Palette | 학원 |
| GIFT_CARD | 상품권 | CreditCard (브랜드 없는 카드) | 공통 |
| GIFT | 선물 | Gift | 공통 |
| TROPHY | 트로피 | Trophy | 공통 |
| MEDAL | 메달 | Medal | 공통 |
| STAR | 별·칭찬 | Star | 공통 |
| TIME_OFF | 조기 퇴근·자유 시간 | Clock | 매장 |
| HEART | 마음 | Heart | 공통 |

- 기본(키 없음): `Ticket`
- 선택 UI: 쿠폰 종류 만들기·수정 폼에 아이콘 격자(라디오 그룹 `role="radiogroup"`, 각 칸에 `aria-label`=화면 이름). 사진 업로드는 없다.
- 아이콘 색: 키별로 정한 배경색 칩(라이트/다크 변수)

### 6.4 아이콘이 보이는 곳

| 화면 | 컴포넌트 | 표시 |
|---|---|---|
| 쿠폰 종류 목록 | `components/coupon/template-panel.tsx` | ○ + 선택 격자 |
| 교환 상품 | `components/academy/exchange-items-panel.tsx` | ○ |
| 학생 포인트 상세 (교환 선택·교환한 쿠폰) | `components/academy/student-points-panel.tsx` | ○ |
| 직원 쿠폰함 | `components/coupon/my-coupons.tsx` | ○ (카드 왼쪽 큰 아이콘) |
| 지급 내역 | `components/coupon/issued-panel.tsx` | ○ (작게) |
| 태블릿 "간식까지 N번" | `pages/KioskPage.tsx` | **D4 결정 후**. 아래 주의 참고 |
| 임금명세서 | `components/payroll/*` | ✕ (넣지 않음) |

**주의**: 태블릿의 "간식까지 N번"은 쿠폰이 아니라 **보상 규칙** 이름이다(`student_reward_rules`, `KioskPoints.nextReward.ruleName`). 규칙은 포인트를 주고, 쿠폰 종류와 이어져 있지 않다. 그래서 쿠폰 아이콘을 바로 쓸 데이터가 없다. 선택지는 다음과 같다(D4).
- (a) 보상 규칙에도 `icon_key`를 둔다(같은 `CouponIcon` 목록, 같은 마이그레이션). 추천.
- (b) 태블릿은 항상 기본 별 아이콘을 쓴다(데이터 변경 없음).

---

## 7. 랜딩 페이지 분리

### 7.1 구조

| URL | 내용 |
|---|---|
| `/` | 한 화면 소개(한 문장 + 일러스트) → **"매장이에요" / "학원이에요"** 큰 카드 두 개 → 로그인·시작하기. 아래에 짧은 공통 장점 3개와 바닥글만 |
| `/store` | 알바 매장 전용: 고민 → 근무표 → 출퇴근(지각·조퇴 판정, 수정 승인) → 주휴·급여(명세서) → 보상 쿠폰 → 직원 화면 → 요금 → FAQ |
| `/academy` | 학원 전용: 고민 → 태블릿 출석(PIN) → 학생 포인트·교환 → 반·시간표 → 강사 근무·급여 → 준비 중(학부모 조회) → 요금 → FAQ |
| `/?for=academy` | `/academy`로 리다이렉트 (`?for=store`는 `/store`) |

- 페이지 파일: `pages/LandingPage.tsx`(고르기), `pages/StoreLandingPage.tsx`, `pages/AcademyLandingPage.tsx`. 공통 조각(`landing-header`, `Section`, `Reveal`, 요금 카드)은 `components/landing/`에 둔다.
- `storeTypeFromParam`은 리다이렉트 한 곳에서만 쓴다. 테스트(`LandingPage.test.tsx`)는 새 구조에 맞춰 옮긴다.
- 회원가입 링크는 업종을 넘겨 만들기 화면에서 미리 선택되게 한다. 기존 쿼리가 있으면 그대로 쓴다. 새 API는 없다.

### 7.2 예시 화면

- 지금 같은 표형 미리보기(`components/landing/previews.tsx`) 대신 **휴대폰·태블릿 목업 SVG + 일러스트**를 쓴다.
- 목업 안 화면은 실제 앱 화면을 단순화해 그린다. 가짜 실명은 쓰지 않는다. 예시 이름은 "김민준"처럼 흔한 이름이나 "직원 A"를 쓴다.
- 목업 1개 ≤ 30KB, `loading="lazy"`(첫 화면 밖)

### 7.3 "준비 중" 규칙

- **없는 기능은 있는 것처럼 쓰지 않는다.** 준비 중인 기능은 회색 점선 카드 + "준비 중" 배지로만 표시한다.
- 지금 기준 준비 중: 학부모 조회·알림(보호자 앱), 위치(GPS) 출근 인증, 학생 본인 계정
- 지금 랜딩의 학원 `upcoming`에 있는 "태블릿 출석 체크"·"출석 포인트 보상"은 **이미 출시**됐다. 준비 중에서 빼고 본 기능으로 옮긴다(PR 2의 첫 작업).
- 요금표·FAQ: 페이지마다 그 업종에 맞는 항목만 둔다. 지금처럼 베타 무료라면 그 문구를 그대로 쓰고, 정해지지 않은 가격은 만들어 쓰지 않는다.

---

## 8. 태블릿 화면

- 큰 글씨·큰 버튼을 유지한다. 숫자 키패드 버튼은 최소 72px, 결과 문장은 `text-3xl` 이상.
- 성공 화면: 4.2의 등원·하원 그림 + 이름 + 시각 + 포인트. 그림은 위쪽 1/3 이내로 둔다.
- 애니메이션: 300ms 이하 + `motion-safe:`. 지금의 `+N점!` zoom(500ms)은 300ms로 줄인다. 글자 bounce(3회 반복)도 1회로 줄인다.
- 결과 화면이 자동으로 닫히는 시간은 그대로 둔다(동작 변경 금지).

---

## 9. (참고) 화면별 적용 요약

| 화면 | 헤더 주요 버튼 | 위쪽 숫자 요약 | 빈 화면 다음 행동 |
|---|---|---|---|
| 학원 오늘 | — | 등원 / 미등원 / 하원 / 지각 | 학생 등록 |
| 학생 | 학생 등록 | 수강 중 / 동의 대기 | 학생 등록 |
| 반·시간표 | 반 만들기 | 반 수 / 이번 주 수업 | 반 만들기 |
| 포인트·쿠폰 | — | 사용 가능 교환 쿠폰 / 이번 달 적립 | 보상 규칙 만들기 |
| 매장 오늘 | — | 출근 / 지각 / 미출근 / 승인 대기 | 근무표 만들기 |
| 근무표 | 근무 추가 | 이번 주 총 시간 / 주휴 대상 | 근무 추가 |
| 출퇴근 | — | 승인 대기 | — |
| 급여 | — | 이번 달 인건비 | 시급 설정 |
| 쿠폰 | 쿠폰 지급 | 사용 가능 / 이번 달 사용 | 쿠폰 종류 만들기 |
| 직원 내 근무 | 출근/퇴근 | 이번 주 근무 시간 | — |
| 내 쿠폰 | — | 사용 가능 N장 | (안내만) |

---

## 10. 지켜야 할 것

1. **기능·API 동작은 바꾸지 않는다.** 예외는 `icon_key` 필드 추가 하나뿐이고, D4에서 (a)를 고르면 보상 규칙 `icon_key`도 포함한다. 권한 판단·검증·문구 의미를 그대로 둔다.
2. **lint 규칙 유지**: oxlint `no-alert`(확인은 `useConfirm`/`usePrompt`), `jsx-a11y/label-has-associated-control`, `jsx-a11y/control-has-associated-label`. 새 아이콘 버튼·격자는 모두 `aria-label`을 단다. PR마다 `npm run lint` error 0.
3. **법정 문구는 그대로 둔다**: 임금명세서(`pay-statement-view`, `printable-statement`), 보호자 동의서(`ConsentFormPage`), 약관·개인정보. 글자·순서·표를 바꾸지 않고 꾸미지 않는다. 공통 헤더만 적용하고 인쇄 결과는 지금과 같게 한다.
4. **태블릿**: 큰 글씨·큰 버튼, 애니메이션 300ms 이하 + `motion-safe`.
5. **화면 용어**: 매장/학원, 직원/강사는 `useOrgTerms`로만 바꾼다. 새 문구도 하드코딩하지 않는다.
6. **테스트**: 기존 vitest 테스트가 깨지면 문구·구조를 확인하고 의도된 변경만 고친다. 동작 테스트는 지우지 않는다.

---

## 11. (참고) 위험

| 위험 | 대응 |
|---|---|
| 메뉴 이동으로 사용자가 길을 잃음 | URL을 유지하고, 첫 접속 때 한 번 "메뉴가 바뀌었어요" 안내(닫으면 localStorage에 기억) |
| 일러스트 저작권 | 4.1 규칙과 13장 기록. PR 리뷰 때 출처 확인 |
| 번들 증가 | 4.4 예산, PR마다 build 크기 기록 |
| `/store`와 `/stores` 혼동 | D6 |
| 마이그레이션 번호 충돌 | 6.2, D5 |

---

## 12. PR 나누기

### PR 1 `feat/ui-foundation` — 공통 기반

바뀌는 파일 (예상)
- 새 파일: `components/ui/page-header.tsx`, `section.tsx`, `empty-state.tsx`, `stat.tsx`, `skeleton.tsx`, `bottom-nav.tsx`, `components/illustrations/*.tsx`(빈 화면 세트 5~6개, 태블릿 2개)
- 수정: `components/ui/app-shell.tsx`(헤더 구조, 하단 탭 자리), `components/store/store-nav.tsx`, `lib/storeNav.ts`(1단 메뉴·역할별 표·`priority`, `secondary` 제거), `pages/StoreSelectPage.tsx`(카드 링크 → 들어가기 + 배지), `index.css`(강조색 변수)
- 테스트: `lib/storeNav.test.ts`(역할 6종 × 메뉴 순서·URL), `empty-state`/`page-header` 마크업 테스트, `bottom-nav`(더보기 시트 열림, `aria-current`)

화면 확인 체크리스트
- [ ] 역할 6종(매장 사장님·매니저·직원, 학원 원장·실장·강사)으로 로그인해 2.2 표대로 메뉴가 나온다
- [ ] 375px: 하단 탭 4개 + 더보기, 본문이 탭에 가리지 않는다. 768px 이상: 상단 메뉴
- [ ] 학원 "강사" 안 탭에서 기존 URL(`schedules`, `attendance`, `payroll`, `coupons`, `work`)로 이동한다
- [ ] 라이트·다크 둘 다 글자 대비가 괜찮다
- [ ] `npm run lint` error 0, `npx vitest run`, `npx tsc -b`, `./gradlew test` 통과
- [ ] `npm run build` 번들 크기 증가를 PR 본문에 기록

### PR 2 `feat/landing-split` — 랜딩 분리

바뀌는 파일 (예상)
- 새 파일: `pages/StoreLandingPage.tsx`, `pages/AcademyLandingPage.tsx`, `components/landing/device-mockup.tsx`, `public/landing/*.svg`
- 수정: `pages/LandingPage.tsx`(고르기 화면으로 축소), `App.tsx`(라우트 `/store`, `/academy`, `?for=` 리다이렉트), `components/landing/landing-header.tsx`, `pages/LandingPage.test.tsx`(나눠 옮김)
- 삭제 후보: `components/landing/previews.tsx`(목업으로 대체)

화면 확인 체크리스트
- [ ] `/?for=academy` → `/academy`, `/?for=store` → `/store` (뒤로 가기 때 다시 리다이렉트되지 않음 = `replace`)
- [ ] 학원 랜딩에서 태블릿 출석·포인트가 본 기능으로 나오고, 준비 중은 학부모 조회 등 실제로 없는 것만
- [ ] 목업·일러스트가 `aria-hidden`이고 설명은 본문 글자로 있다
- [ ] 375px / 1280px, 라이트·다크
- [ ] Lighthouse 성능 점수가 지금보다 떨어지지 않음(첫 화면 이미지 지연 로딩)
- [ ] lint·vitest·tsc 통과

### PR 3 `feat/ui-apply-coupon-icons` — 앱 화면 적용 + 쿠폰 아이콘

필요하면 `-backend`/`-web`로 나눈다(기존 관례).

바뀌는 파일 (예상)
- 백엔드
  - `db/migration/V{n}__coupon_template_icon.sql`(6.2, D4가 (a)면 `student_reward_rules.icon_key`도)
  - `coupon/domain/CouponIcon.java`, `CouponTemplate.java`(`changeIcon`)
  - `CouponTemplateRequest/Response`, `CouponResponse`, `ExchangeItemResponse`, (D4a) `KioskPoints`·규칙 DTO
  - 테스트: `V{n}MigrationTest`, `CouponTemplate` 컨트롤러 테스트(허용 키·잘못된 키 400·생략 시 NULL)
- 웹
  - `lib/couponIcons.ts`(키 → 아이콘·이름·색), `components/coupon/coupon-icon.tsx`, `icon-picker.tsx`
  - 6.4 표의 화면들
  - 페이지마다 `PageHeader`·`Section`·`EmptyState`·`Stat` 적용(1장 화면 전부)
  - 학원 포인트·쿠폰 탭에 학생 쿠폰 사용 처리 추가(D3)
  - 표 → 모바일 카드(3.5)
  - 태블릿 애니메이션 시간 조정(8장)

화면 확인 체크리스트
- [ ] 쿠폰 종류에서 아이콘을 고르고 저장 → 목록·교환 상품·학생 포인트·직원 쿠폰함·지급 내역에 같은 아이콘. 아이콘이 없는 기존 종류는 기본 쿠폰 아이콘
- [ ] 임금명세서·동의서·약관 화면과 인쇄 결과가 이전과 같다(글자 비교)
- [ ] 1장 표의 빈 화면 31곳이 `EmptyState`이고, 권한 없는 역할에게 버튼이 안 보인다
- [ ] 학원: 학생 교환 쿠폰 코드를 포인트·쿠폰 화면에서 사용 처리할 수 있다
- [ ] 태블릿: 등원 성공 그림 + 글자, 애니메이션 300ms 이하, 시스템 "동작 줄이기"에서는 움직이지 않음
- [ ] 375px에서 표 화면이 카드 목록으로 바뀐다
- [ ] 라이트·다크, 역할 6종
- [ ] `./gradlew test`(마이그레이션 테스트 포함), lint·vitest·tsc 통과

---

## 13. 그림 출처 기록

| 파일 | 출처 | 라이선스 |
|---|---|---|
| `lucide-react` 아이콘 | https://lucide.dev | ISC |
| `components/illustrations/*` | 직접 제작 (PR 1) | 저장소 라이선스 |
| (외부 세트를 쓰면 여기에 추가) | | |

---

## 14. 결정 필요

| # | 질문 | 선택지 | 추천 |
|---|---|---|---|
| D1 | 모바일 내비게이션 | 하단 탭 / 햄버거 | **하단 탭** (2.3) |
| D2 | 매장 "오늘" | 새 요약 페이지(`/stores/:id/today`를 매장에도) / 출퇴근 "오늘" 탭을 첫 화면으로 | 새 요약 페이지 (기존 API 조합만) |
| D3 | 학원 학생 쿠폰 사용 처리 위치 | 포인트·쿠폰으로 완전히 이동 / 포인트·쿠폰 + 강사 쿠폰 화면 둘 다 | 둘 다 (코드 입력은 어느 쿠폰이든 처리하므로 막을 이유 없음, 학생 쪽 입구를 추가) |
| D4 | 태블릿 "간식까지 N번" 아이콘 | (a) 보상 규칙에도 `icon_key` / (b) 기본 별 아이콘 | (a) |
| D5 | 아이콘 마이그레이션과 보호자 V21 순서 | 보호자 먼저 머지 → 아이콘 V22 / 아이콘 먼저 → 보호자 번호를 다음 빈 번호로 재지정 | 머지 시점에 먼저 들어가는 쪽이 다음 빈 번호. 문서 `academy.md` 3장 규칙과 같게 |
| D6 | 랜딩 URL `/store`가 앱 `/stores`와 헷갈림 | `/store`·`/academy` 유지 / `/for-store`·`/for-academy` / `/biz/store` | 요청대로 `/store`·`/academy`. 대신 로그인 사용자는 `/store`에서 "내 일터로" 버튼을 크게 |
| D7 | 다크 모드 켜기 | 시스템 설정 따름 / 전환 버튼(시스템·라이트·다크) / 지금처럼 없음 | 시스템 설정 따름 + 사용자 메뉴에 전환 |
| D8 | 일러스트 출처 | 직접 제작 / 라이선스 명확한 외부 세트 | 직접 제작 (단순 선화, 4KB 이하) |
| D9 | 매니저 메뉴 6개 초과 | "내 근무·명세서"를 `work` 안 탭으로 묶기 / 7개 허용 | 묶기 (2.2) |
| D10 | 첫 접속 "메뉴가 바뀌었어요" 안내 | 넣기 / 안 넣기 | 넣기 (한 번만) |
