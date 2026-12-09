package com.seungwon.hrreward.global.mail;

// 본문에는 재설정 링크·인증 코드가 들어가므로 toString()에서 빼서 로그에 찍히지 않게 한다
public record MailMessage(String to, String subject, String html) {

    @Override
    public String toString() {
        return "MailMessage[to=" + maskEmail(to) + ", subject=" + subject + "]";
    }

    // hong@gmail.com → h***@gmail.com
    public static String maskEmail(String email) {
        int at = email == null ? -1 : email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }
}
