package com.seungwon.hrreward.studentaccount.domain;

import java.util.List;

/**
 * 학생 계정 안내·동의 문안 (결정 8). 학원 동의서(ConsentForm)와 별개: 학원이 아니라 서비스가 학생 계정을 처리하는 것에 대한 동의다.
 * 보호자용(GUARDIAN 계정, 법정대리인 동의)과 본인용(SELF 계정, 만 14세 이상 본인 동의) 두 가지. 문안을 바꾸면 버전을 올린다
 */
public record StudentAccountConsentText(String version, String title, List<String> items, String purpose,
                                        String retention, String withdrawal) {

    private static final List<String> ITEMS = List.of(
            "로그인 ID",
            "비밀번호 (암호화해 저장하며 누구도 원문을 볼 수 없습니다)",
            "학생 이름 (학원에 등록된 이름을 그대로 씁니다)");
    private static final String PURPOSE =
            "학생 본인이 학원 출석 기록, 포인트, 쿠폰을 직접 확인하기 위해서입니다. 학생 계정으로는 조회만 할 수 있습니다.";
    private static final String RETENTION =
            "학생 계정을 삭제하거나 학원이 연결을 해제할 때까지, 또는 학원이 학생 정보를 파기할 때까지 보관합니다. "
                    + "삭제하면 로그인 ID와 이름을 바로 지웁니다.";

    /** 보호자가 만 14세 미만 자녀의 학생 계정을 만들 때 (법정대리인 동의) */
    public static final StudentAccountConsentText GUARDIAN = new StudentAccountConsentText("SA-G-1",
            "자녀 학생 계정 안내 및 법정대리인 동의", ITEMS, PURPOSE, RETENTION,
            "보호자 앱에서 언제든 학생 계정을 삭제하면 동의를 철회할 수 있습니다. "
                    + "이 자녀에 연결된 다른 보호자도 삭제할 수 있고, 학원에 연결 해제를 요청할 수도 있습니다.");

    /** 만 14세 이상 학생이 학원 코드로 자기 학생 계정을 만들 때 (본인 동의) */
    public static final StudentAccountConsentText SELF = new StudentAccountConsentText("SA-S-1",
            "학생 계정 안내 및 본인 동의", ITEMS, PURPOSE, RETENTION,
            "학생 계정 화면에서 언제든 계정을 삭제하면 동의를 철회할 수 있습니다. 학원에 연결 해제를 요청할 수도 있습니다.");
}
