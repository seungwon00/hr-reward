package com.seungwon.hrreward.global.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // Common
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "C001", "입력값이 올바르지 않습니다."),
    INVALID_TYPE(HttpStatus.BAD_REQUEST, "C002", "입력값의 타입이 올바르지 않습니다."),
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "C003", "요청 본문을 읽을 수 없습니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "C004", "인증이 필요합니다."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "C005", "접근 권한이 없습니다."),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "C006", "요청한 리소스를 찾을 수 없습니다."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "C007", "지원하지 않는 HTTP 메서드입니다."),
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "C008", "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요."),
    SESSION_CHECK_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "C009", "일시적으로 로그인 상태를 확인할 수 없습니다. 잠시 후 다시 시도해 주세요."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "C999", "서버 내부 오류가 발생했습니다."),

    // User
    USER_ALREADY_WITHDRAWN(HttpStatus.CONFLICT, "U001", "이미 탈퇴한 회원입니다."),
    EMAIL_DUPLICATED(HttpStatus.CONFLICT, "U002", "이미 사용 중인 이메일입니다."),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "U003", "회원을 찾을 수 없습니다."),

    // Auth
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "A001", "이메일 또는 비밀번호가 올바르지 않습니다."),
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "A002", "유효하지 않은 토큰입니다."),
    EXPIRED_TOKEN(HttpStatus.UNAUTHORIZED, "A003", "만료된 토큰입니다."),
    INVALID_RESET_TOKEN(HttpStatus.BAD_REQUEST, "A004", "비밀번호 재설정 링크가 만료되었거나 이미 사용되었습니다. 다시 요청해 주세요."),
    EMAIL_ALREADY_VERIFIED(HttpStatus.CONFLICT, "A005", "이미 인증된 이메일입니다."),
    VERIFICATION_CODE_MISMATCH(HttpStatus.BAD_REQUEST, "A006", "인증 코드가 올바르지 않습니다."),
    VERIFICATION_CODE_EXPIRED(HttpStatus.BAD_REQUEST, "A007", "인증 코드가 만료되었거나 입력 횟수를 초과했습니다. 새 코드를 받아 주세요."),
    EMAIL_NOT_VERIFIED(HttpStatus.FORBIDDEN, "A008", "이메일 인증 후 이용할 수 있습니다."),
    TERMS_AGREEMENT_REQUIRED(HttpStatus.BAD_REQUEST, "A009", "필수 약관에 동의해 주세요."),
    TERMS_VERSION_OUTDATED(HttpStatus.CONFLICT, "A010", "약관이 변경되었습니다. 새 약관을 확인하고 다시 동의해 주세요."),
    SESSION_EXPIRED(HttpStatus.UNAUTHORIZED, "A011", "로그인 세션이 종료되었습니다. 다시 로그인해 주세요."),
    CSRF_HEADER_MISSING(HttpStatus.FORBIDDEN, "A012", "허용되지 않은 요청입니다."),
    CHILD_ACCOUNT_RESTRICTED(HttpStatus.FORBIDDEN, "A013", "학생 계정으로는 이용할 수 없습니다."),

    // Store
    STORE_ALREADY_CLOSED(HttpStatus.CONFLICT, "S001", "이미 운영을 종료한 곳입니다."),
    STORE_CLOSED(HttpStatus.CONFLICT, "S003", "운영을 종료한 곳입니다."),

    // Store member
    INVALID_MEMBER_STATUS(HttpStatus.CONFLICT, "M001", "현재 직원 상태에서는 처리할 수 없습니다."),
    OWNER_CANNOT_RESIGN(HttpStatus.CONFLICT, "M002", "소유자는 퇴사 처리할 수 없습니다."),
    OWNER_ROLE_NOT_CHANGEABLE(HttpStatus.CONFLICT, "M003", "소유자 역할로 변경하거나 소유자의 역할을 변경할 수 없습니다."),
    ALREADY_STORE_MEMBER(HttpStatus.CONFLICT, "M004", "이미 소속되어 있거나 가입 신청 중인 곳입니다."),
    MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "M005", "직원을 찾을 수 없습니다."),

    // Store invitation
    INVITATION_REVOKED(HttpStatus.CONFLICT, "I001", "폐기된 초대 코드입니다."),
    INVITATION_EXPIRED(HttpStatus.CONFLICT, "I002", "만료된 초대 코드입니다."),
    INVITATION_EXHAUSTED(HttpStatus.CONFLICT, "I003", "사용 횟수를 모두 소진한 초대 코드입니다."),
    INVITATION_NOT_FOUND(HttpStatus.NOT_FOUND, "I004", "유효한 초대 코드가 없습니다."),
    INVITATION_CONFLICT(HttpStatus.CONFLICT, "I005", "초대 코드가 동시에 변경되었습니다. 다시 시도해 주세요."),

    // Work schedule
    SCHEDULE_NOT_FOUND(HttpStatus.NOT_FOUND, "W001", "근무 일정을 찾을 수 없습니다."),
    SCHEDULE_INVALID_RANGE(HttpStatus.BAD_REQUEST, "W002", "근무 시간이 올바르지 않습니다. 종료는 시작 이후, 최대 24시간, 분 단위로 입력해 주세요."),
    SCHEDULE_OVERLAP(HttpStatus.CONFLICT, "W003", "같은 직원의 다른 근무와 시간이 겹칩니다."),
    SCHEDULE_INVALID_BREAK(HttpStatus.BAD_REQUEST, "W004", "휴게시간은 0분 이상, 근무 시간보다 짧아야 합니다."),
    SCHEDULE_HAS_ATTENDANCE(HttpStatus.CONFLICT, "W005", "출근 기록이 있는 근무는 수정하거나 삭제할 수 없습니다."),
    SWAP_NOT_FOUND(HttpStatus.NOT_FOUND, "W006", "대타 요청을 찾을 수 없습니다."),
    SWAP_ALREADY_OPEN(HttpStatus.CONFLICT, "W007", "이미 대타를 구하고 있는 근무입니다."),
    SWAP_NOT_OPEN(HttpStatus.CONFLICT, "W008", "이미 처리된 대타 요청입니다."),
    SWAP_SHIFT_STARTED(HttpStatus.CONFLICT, "W009", "이미 시작한 근무입니다."),
    SWAP_OWN_SHIFT(HttpStatus.CONFLICT, "W010", "본인 근무는 받을 수 없습니다."),
    SWAP_NOT_TAKEN(HttpStatus.CONFLICT, "W011", "현재 확정된 대타만 되돌릴 수 있습니다."),
    SWAP_CANCEL_FORBIDDEN(HttpStatus.FORBIDDEN, "W012", "요청한 사람이나 관리자만 취소할 수 있습니다."),
    SCHEDULE_CHANGED(HttpStatus.CONFLICT, "W013", "일정이 방금 바뀌었습니다. 새로고침 후 다시 시도해 주세요."),

    // Attendance
    ALREADY_CLOCKED_IN(HttpStatus.CONFLICT, "T001", "이미 출근한 상태입니다. 먼저 퇴근해 주세요."),
    NOT_CLOCKED_IN(HttpStatus.CONFLICT, "T002", "출근 기록이 없습니다."),
    CLOCK_OUT_EXPIRED(HttpStatus.CONFLICT, "T003", "퇴근할 수 있는 시간이 지났습니다. 관리자에게 기록 수정을 요청해 주세요."),
    ATTENDANCE_RECORD_NOT_FOUND(HttpStatus.NOT_FOUND, "T004", "출퇴근 기록을 찾을 수 없습니다."),
    CORRECTION_INVALID_RANGE(HttpStatus.BAD_REQUEST, "T005", "퇴근 시각은 출근 시각보다 늦어야 합니다."),
    CORRECTION_FUTURE_TIME(HttpStatus.BAD_REQUEST, "T006", "아직 지나지 않은 시각으로는 고칠 수 없습니다."),
    CORRECTION_TOO_LONG(HttpStatus.BAD_REQUEST, "T007", "근무 시간이 출퇴근 규칙의 범위를 벗어났습니다."),
    CORRECTION_OVERLAP(HttpStatus.CONFLICT, "T008", "같은 직원의 다른 출퇴근 기록이나 대기 요청과 시간이 겹칩니다."),
    CORRECTION_RECORD_IN_PROGRESS(HttpStatus.CONFLICT, "T009", "근무 중인 기록은 퇴근한 뒤에 고칠 수 있습니다."),
    CORRECTION_PENDING_EXISTS(HttpStatus.CONFLICT, "T010", "승인 대기 중인 수정 요청이 있습니다. 요청을 먼저 처리해 주세요."),
    CORRECTION_REQUEST_NOT_FOUND(HttpStatus.NOT_FOUND, "T011", "수정 요청을 찾을 수 없습니다."),
    CORRECTION_REQUEST_DECIDED(HttpStatus.CONFLICT, "T012", "이미 처리된 수정 요청입니다."),
    CORRECTION_SELF_APPROVAL_FORBIDDEN(HttpStatus.FORBIDDEN, "T013", "본인의 수정 요청은 직접 승인할 수 없습니다."),
    ATTENDANCE_RECORD_NOT_CORRECTED(HttpStatus.CONFLICT, "T014", "수정되지 않은 기록이라 되돌릴 것이 없습니다."),
    SCHEDULE_ALREADY_HAS_ATTENDANCE(HttpStatus.CONFLICT, "T015", "이미 출퇴근 기록이 있는 근무입니다."),

    // Attendance closing
    ATTENDANCE_PERIOD_CLOSED(HttpStatus.CONFLICT, "K001", "근태가 마감된 기간의 근무는 변경할 수 없습니다."),
    CLOSING_PERIOD_NOT_ENDED(HttpStatus.CONFLICT, "K002", "아직 끝나지 않은 기간은 마감할 수 없습니다."),
    ALREADY_CLOSED(HttpStatus.CONFLICT, "K003", "이미 마감된 기간입니다."),
    CLOSING_HAS_WORK_IN_PROGRESS(HttpStatus.CONFLICT, "K004", "출근 전이거나 근무 중인 일정이 있어 마감할 수 없습니다."),
    CLOSING_NOT_FOUND(HttpStatus.NOT_FOUND, "K005", "마감 기록을 찾을 수 없습니다."),
    CLOSING_HAS_APPROVED_REWARD(HttpStatus.CONFLICT, "K006", "보상이 지급된 마감은 취소할 수 없습니다."),
    CLOSING_HAS_PENDING_CORRECTIONS(HttpStatus.CONFLICT, "K007", "승인 대기 중인 출퇴근 수정 요청이 있어 마감할 수 없습니다."),

    // Coupon
    COUPON_TEMPLATE_NOT_FOUND(HttpStatus.NOT_FOUND, "P001", "쿠폰 종류를 찾을 수 없습니다."),
    COUPON_TEMPLATE_INACTIVE(HttpStatus.CONFLICT, "P002", "사용 중지된 쿠폰 종류는 지급할 수 없습니다."),
    COUPON_NOT_FOUND(HttpStatus.NOT_FOUND, "P003", "쿠폰을 찾을 수 없습니다."),
    COUPON_ALREADY_USED(HttpStatus.CONFLICT, "P004", "이미 사용한 쿠폰입니다."),
    COUPON_EXPIRED(HttpStatus.CONFLICT, "P005", "유효 기간이 지난 쿠폰입니다."),
    COUPON_CANCELLED(HttpStatus.CONFLICT, "P006", "지급이 취소된 쿠폰입니다."),
    COUPON_INVALID_RECIPIENT(HttpStatus.CONFLICT, "P007", "쿠폰을 받을 수 없는 직원입니다. 근무 중인 직원·매니저에게만, 본인 외의 사람에게 지급할 수 있습니다."),
    COUPON_OWN_REDEMPTION(HttpStatus.CONFLICT, "P008", "본인이 받은 쿠폰은 직접 사용 처리할 수 없습니다. 다른 관리자에게 요청해 주세요."),

    // Reward
    REWARD_RULE_NOT_FOUND(HttpStatus.NOT_FOUND, "R001", "보상 규칙을 찾을 수 없습니다."),
    REWARD_CANDIDATE_NOT_FOUND(HttpStatus.NOT_FOUND, "R002", "보상 대상을 찾을 수 없습니다."),
    REWARD_CANDIDATE_DECIDED(HttpStatus.CONFLICT, "R003", "이미 지급되었거나 무효가 된 보상 대상입니다."),
    REWARD_RULE_INVALID(HttpStatus.BAD_REQUEST, "R004", "보상 규칙 조건이 올바르지 않습니다."),
    REWARD_RULE_TYPE_NOT_CHANGEABLE(HttpStatus.CONFLICT, "R005", "보상 규칙의 유형은 바꿀 수 없습니다. 다른 유형은 새 규칙으로 만들어 주세요."),

    // Y: 급여 (Y005·Y006은 마감·명세서 PR에서)
    HOURLY_WAGE_NOT_FOUND(HttpStatus.NOT_FOUND, "Y001", "시급 기록을 찾을 수 없습니다."),
    HOURLY_WAGE_DUPLICATE_DATE(HttpStatus.CONFLICT, "Y002", "같은 날짜에 적용되는 시급이 이미 있습니다."),
    HOURLY_WAGE_IN_CLOSED_PERIOD(HttpStatus.CONFLICT, "Y003", "근태가 마감된 기간에 적용되는 시급은 바꿀 수 없습니다."),
    PAYROLL_HIDDEN(HttpStatus.FORBIDDEN, "Y004", "이곳은 예상 급여를 보여 주지 않습니다."),
    PAY_STATEMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Y005", "임금명세서를 찾을 수 없습니다."),
    WORKFORCE_SIZE_NOT_SET(HttpStatus.CONFLICT, "Y006", "급여를 확정하려면 상시 근로자 5인 이상 여부를 먼저 선택해 주세요."),
    MEMBER_WAGE_CLEAR_INVALID(HttpStatus.BAD_REQUEST, "Y007", "기본 시급은 비워 둘 수 없습니다."),

    // Kiosk (학원 출석 태블릿). 실패 이유를 드러내지 않도록 PIN 실패는 모두 D005
    KIOSK_PAIRING_CODE_INVALID(HttpStatus.BAD_REQUEST, "D001", "연결 코드가 맞지 않거나 만료되었습니다."),
    KIOSK_DEVICE_UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "D002", "이 태블릿은 연결이 끊겼습니다. 원장님께 문의해 주세요."),
    KIOSK_DEVICE_LOCKED(HttpStatus.LOCKED, "D003", "잘못된 입력이 많아 잠겼습니다. 원장님께 문의해 주세요."),
    KIOSK_DEVICE_NOT_FOUND(HttpStatus.NOT_FOUND, "D004", "태블릿을 찾을 수 없습니다."),
    KIOSK_PIN_NOT_MATCHED(HttpStatus.BAD_REQUEST, "D005", "번호를 다시 확인해 주세요."),
    KIOSK_CONFIRM_EXPIRED(HttpStatus.CONFLICT, "D006", "시간이 지났어요. 번호를 다시 입력해 주세요."),
    KIOSK_TOO_SOON(HttpStatus.CONFLICT, "D007", "방금 등원했어요."),
    KIOSK_DEVICE_STATE_INVALID(HttpStatus.CONFLICT, "D008", "지금 태블릿 상태에서는 할 수 없습니다."),

    // Student / Class (학원)
    STUDENT_NOT_FOUND(HttpStatus.NOT_FOUND, "E001", "학생을 찾을 수 없습니다."),
    STUDENT_NOT_ACTIVE(HttpStatus.CONFLICT, "E003", "수강 중인 학생이 아닙니다."),
    PIN_GENERATION_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "E004", "PIN을 만들지 못했습니다. 다시 시도해 주세요."),
    CLASS_NOT_FOUND(HttpStatus.NOT_FOUND, "E005", "반을 찾을 수 없습니다."),
    CLASS_SCHEDULE_OVERLAP(HttpStatus.CONFLICT, "E006", "같은 반의 수업 시간이 겹칩니다."),
    ENROLLMENT_DUPLICATE(HttpStatus.CONFLICT, "E007", "이미 이 반에 등록된 학생입니다."),
    ACADEMY_ONLY(HttpStatus.NOT_FOUND, "E008", "학원에서만 쓸 수 있는 기능입니다."),
    STUDENT_VISIT_NOT_FOUND(HttpStatus.NOT_FOUND, "E009", "출석 기록을 찾을 수 없습니다."),
    STUDENT_PERIOD_CLOSED(HttpStatus.CONFLICT, "E010", "마감된 달의 학생 출석은 바꿀 수 없습니다. 마감을 취소한 뒤 고쳐 주세요."),
    STUDENT_CLOSING_NOT_ALLOWED(HttpStatus.CONFLICT, "E011", "아직 마감할 수 없는 달입니다. 끝난 달만 마감할 수 있습니다."),
    CLASS_NAME_DUPLICATE(HttpStatus.CONFLICT, "E012", "같은 이름의 반이 이미 있습니다."),
    ENROLLMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "E013", "이 반에 등록된 학생이 아닙니다."),
    ACADEMY_HOLIDAY_DUPLICATE(HttpStatus.CONFLICT, "E014", "같은 날 같은 대상의 휴원·휴강이 이미 있습니다."),
    ACADEMY_HOLIDAY_NOT_FOUND(HttpStatus.NOT_FOUND, "E015", "휴원·휴강 기록을 찾을 수 없습니다."),
    CLASS_INACTIVE(HttpStatus.CONFLICT, "E016", "운영을 멈춘 반입니다."),
    STUDENT_VISIT_IN_PROGRESS(HttpStatus.CONFLICT, "E017", "아직 하원하지 않은 기록은 고칠 수 없습니다. 하원 후에 고치거나 무효 처리해 주세요."),
    STUDENT_SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "E018", "그날 이 학생의 수업이 없습니다."),
    SESSION_MARK_NOT_FOUND(HttpStatus.NOT_FOUND, "E019", "결석·출석 처리 기록을 찾을 수 없습니다."),
    STUDENT_VISIT_VOIDED(HttpStatus.CONFLICT, "E020", "무효 처리된 출석 기록입니다."),
    STUDENT_GROUP_NOT_FOUND(HttpStatus.NOT_FOUND, "E021", "소속 반을 찾을 수 없습니다."),
    STUDENT_GROUP_NAME_DUPLICATE(HttpStatus.CONFLICT, "E022", "같은 이름의 소속 반이 이미 있습니다."),
    STUDENT_GROUP_CLOSED(HttpStatus.CONFLICT, "E023", "닫은 소속 반입니다."),
    STUDENT_BIRTH_DATE_INVALID(HttpStatus.BAD_REQUEST, "E024", "생년월일은 오늘보다 이전이어야 합니다."),
    STUDENT_BIRTH_DATE_CONSENT_REQUIRED(HttpStatus.BAD_REQUEST, "E025", "새 동의서를 받은 뒤 입력할 수 있어요."),
    // 보호자 출석 연락
    ATTENDANCE_NOTICE_NOT_FOUND(HttpStatus.NOT_FOUND, "E026", "출석 연락을 찾을 수 없습니다."),
    ATTENDANCE_NOTICE_DATE_INVALID(HttpStatus.BAD_REQUEST, "E027", "오늘부터 30일 안의 날짜만 보낼 수 있어요."),
    ATTENDANCE_NOTICE_DUPLICATE(HttpStatus.CONFLICT, "E028", "같은 날 같은 연락을 이미 보냈어요."),
    ATTENDANCE_NOTICE_ALREADY_CLOSED(HttpStatus.CONFLICT, "E029", "이미 처리되었거나 취소된 연락입니다."),

    // Points (학생 포인트)
    INSUFFICIENT_POINTS(HttpStatus.CONFLICT, "B001", "포인트가 부족합니다."),
    STUDENT_REWARD_RULE_NOT_FOUND(HttpStatus.NOT_FOUND, "B002", "보상 규칙을 찾을 수 없습니다."),
    EXCHANGE_ITEM_UNAVAILABLE(HttpStatus.CONFLICT, "B003", "지금 교환할 수 없는 상품입니다."),
    EXCHANGE_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "B004", "교환 상품을 찾을 수 없습니다."),

    // Student account (학생 계정). 코드 실패는 없음·만료·사용·폐기·학생 비활성을 구분하지 않는다(L001)
    STUDENT_ACCOUNT_CODE_INVALID(HttpStatus.BAD_REQUEST, "L001", "학생 연결 코드가 맞지 않거나 만료되었습니다."),
    STUDENT_ACCOUNT_EXISTS(HttpStatus.CONFLICT, "L002", "이미 학생 계정이 있습니다."),
    LOGIN_ID_DUPLICATED(HttpStatus.CONFLICT, "L003", "이미 사용 중인 로그인 ID입니다."),
    STUDENT_ACCOUNT_NOT_MANAGEABLE(HttpStatus.FORBIDDEN, "L004", "이 학생 계정을 관리할 권한이 없습니다."),
    STUDENT_ACCOUNT_AGE_MISMATCH(HttpStatus.CONFLICT, "L005", "학생 나이에 맞지 않는 방법입니다. 만 14세 미만은 보호자가, 만 14세 이상은 학생 본인이 학원 코드로 만듭니다."),
    STUDENT_ACCOUNT_NOT_FOUND(HttpStatus.NOT_FOUND, "L006", "학생 계정을 찾을 수 없습니다."),
    STUDENT_ACCOUNT_CONSENT_OUTDATED(HttpStatus.CONFLICT, "L007", "학생 계정 안내가 변경되었습니다. 새 안내를 확인하고 다시 동의해 주세요."),
    // 401이 아니다: 로그인은 되어 있고 본인 확인만 틀렸다 (401이면 웹이 토큰 재발급·로그아웃으로 처리한다)
    STUDENT_PASSWORD_MISMATCH(HttpStatus.BAD_REQUEST, "L008", "현재 비밀번호가 올바르지 않습니다."),

    // Guardian (보호자). 연결 코드 실패는 없음·만료·사용됨을 구분하지 않는다(G001), 남의 자녀는 404(G003)로 숨긴다
    LINK_CODE_INVALID(HttpStatus.BAD_REQUEST, "G001", "연결 코드가 맞지 않거나 만료되었습니다."),
    ALREADY_LINKED(HttpStatus.CONFLICT, "G002", "이미 연결된 자녀입니다."),
    CHILD_NOT_FOUND(HttpStatus.NOT_FOUND, "G003", "자녀 정보를 찾을 수 없습니다."),
    GUARDIAN_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "G004", "보호자는 4명까지 연결할 수 있습니다."),
    GUARDIAN_LINK_NOT_FOUND(HttpStatus.NOT_FOUND, "G005", "보호자 연결을 찾을 수 없습니다."),

    // Consent (보호자 동의)
    CONSENT_ALREADY_GRANTED(HttpStatus.CONFLICT, "N001", "이미 동의가 기록되어 있습니다."),
    CONSENT_NOT_GRANTED(HttpStatus.CONFLICT, "N002", "철회할 동의가 없습니다."),
    CONSENT_VERSION_OUTDATED(HttpStatus.CONFLICT, "N003", "동의서가 바뀌었습니다. 새 동의서를 확인하고 다시 동의해 주세요.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
