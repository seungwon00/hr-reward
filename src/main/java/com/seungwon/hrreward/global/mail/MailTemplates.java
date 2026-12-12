package com.seungwon.hrreward.global.mail;

import org.springframework.web.util.HtmlUtils;

// 메일 본문 (한국어, 간단한 HTML). 사용자 입력(이름)은 반드시 이스케이프한다
public final class MailTemplates {

    private MailTemplates() {
    }

    public static MailMessage passwordReset(String to, String name, String resetUrl, long validMinutes) {
        String body = """
                <p>%s님, 안녕하세요.</p>
                <p>비밀번호 재설정을 요청하셨어요. 아래 버튼을 눌러 새 비밀번호를 정해 주세요.</p>
                <p><a href="%s" style="display:inline-block;padding:12px 20px;background:#7c3aed;color:#ffffff;border-radius:8px;text-decoration:none">비밀번호 재설정하기</a></p>
                <p>링크는 %d분 동안, 한 번만 쓸 수 있어요.</p>
                <p style="color:#6b7280">본인이 요청하지 않았다면 이 메일은 무시하셔도 됩니다. 비밀번호는 바뀌지 않아요.</p>
                """.formatted(HtmlUtils.htmlEscape(name), HtmlUtils.htmlEscape(resetUrl), validMinutes);
        return new MailMessage(to, "[HR Reward] 비밀번호 재설정 안내", layout(body));
    }

    public static MailMessage passwordChanged(String to, String name) {
        String body = """
                <p>%s님, 안녕하세요.</p>
                <p>계정의 비밀번호가 변경되었어요. 보안을 위해 모든 기기에서 로그아웃되었습니다.</p>
                <p style="color:#6b7280">본인이 변경하지 않았다면 바로 비밀번호 찾기로 비밀번호를 다시 바꿔 주세요.</p>
                """.formatted(HtmlUtils.htmlEscape(name));
        return new MailMessage(to, "[HR Reward] 비밀번호가 변경되었어요", layout(body));
    }

    public static MailMessage verificationCode(String to, String name, String code, long validMinutes) {
        String body = """
                <p>%s님, 안녕하세요.</p>
                <p>HR Reward 이메일 인증 코드예요. 화면에 아래 6자리를 입력해 주세요.</p>
                <p style="font-size:28px;font-weight:bold;letter-spacing:6px">%s</p>
                <p>코드는 %d분 동안 쓸 수 있어요.</p>
                <p style="color:#6b7280">본인이 가입하지 않았다면 이 메일은 무시하셔도 됩니다.</p>
                """.formatted(HtmlUtils.htmlEscape(name), code, validMinutes);
        return new MailMessage(to, "[HR Reward] 이메일 인증 코드", layout(body));
    }

    private static String layout(String body) {
        return """
                <!doctype html>
                <html lang="ko">
                <body style="font-family:sans-serif;font-size:15px;line-height:1.6;color:#111827">
                %s
                <hr style="border:none;border-top:1px solid #e5e7eb">
                <p style="color:#9ca3af;font-size:12px">HR Reward · 이 메일은 발신 전용입니다.</p>
                </body>
                </html>
                """.formatted(body);
    }
}
