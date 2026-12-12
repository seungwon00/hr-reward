package com.seungwon.hrreward.global.mail;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// 테스트용: 보낸 메일을 메모리에 쌓는다. failing(true)면 발송 실패를 흉내 낸다
public class RecordingEmailSender implements EmailSender {

    private static final Pattern RESET_TOKEN = Pattern.compile("#token=([A-Za-z0-9_-]+)");
    private static final Pattern VERIFICATION_CODE = Pattern.compile(">(\\d{6})<");

    private final List<MailMessage> sent = new CopyOnWriteArrayList<>();
    private volatile boolean failing;

    @Override
    public void send(MailMessage message) {
        if (failing) {
            throw new IllegalStateException("SMTP down (test)");
        }
        sent.add(message);
    }

    public List<MailMessage> sent() {
        return List.copyOf(sent);
    }

    public List<MailMessage> sentTo(String to) {
        return sent.stream().filter(m -> m.to().equals(to)).toList();
    }

    public void failing(boolean failing) {
        this.failing = failing;
    }

    public void clear() {
        sent.clear();
        failing = false;
    }

    // 마지막 이메일 인증 코드 메일의 코드
    public String lastVerificationCode(String to) {
        List<MailMessage> mails = sentTo(to);
        for (int i = mails.size() - 1; i >= 0; i--) {
            Matcher matcher = VERIFICATION_CODE.matcher(mails.get(i).html());
            if (matcher.find()) {
                return matcher.group(1);
            }
        }
        throw new AssertionError("no verification mail to " + to);
    }

    // 마지막 비밀번호 재설정 메일의 토큰
    public String lastResetToken(String to) {
        List<MailMessage> mails = sentTo(to);
        for (int i = mails.size() - 1; i >= 0; i--) {
            Matcher matcher = RESET_TOKEN.matcher(mails.get(i).html());
            if (matcher.find()) {
                return matcher.group(1);
            }
        }
        throw new AssertionError("no reset mail to " + to);
    }
}
