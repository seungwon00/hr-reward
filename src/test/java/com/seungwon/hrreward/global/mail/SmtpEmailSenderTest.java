package com.seungwon.hrreward.global.mail;

import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 실제 SMTP 프로토콜로 보내지는지 GreenMail(테스트용 메일 서버)로 확인
class SmtpEmailSenderTest {

    @RegisterExtension
    static GreenMailExtension greenMail = new GreenMailExtension(ServerSetupTest.SMTP);

    @Test
    void sendsUtf8HtmlMail() throws Exception {
        JavaMailSenderImpl javaMailSender = new JavaMailSenderImpl();
        javaMailSender.setHost("127.0.0.1");
        javaMailSender.setPort(greenMail.getSmtp().getPort());
        javaMailSender.setDefaultEncoding("UTF-8");
        SmtpEmailSender sender = new SmtpEmailSender(javaMailSender,
                new MailProperties("HR Reward <no-reply@hr-reward.local>", "http://localhost:5173"));

        sender.send(MailTemplates.passwordReset("user@test.com", "홍<길동>", "http://localhost:5173/reset-password#token=abc", 30));

        MimeMessage[] received = greenMail.getReceivedMessages();
        assertThat(received).hasSize(1);
        MimeMessage mail = received[0];
        assertThat(mail.getSubject()).isEqualTo("[HR Reward] 비밀번호 재설정 안내");
        assertThat(((InternetAddress) mail.getFrom()[0]).getAddress()).isEqualTo("no-reply@hr-reward.local");
        assertThat(mail.getContentType()).startsWith("text/html").containsIgnoringCase("charset=UTF-8");
        assertThat(mail.getContent().toString())
                .contains("홍&lt;길동&gt;님")
                .contains("http://localhost:5173/reset-password#token=abc")
                .contains("30분");
    }

    // 인증 없는 SMTP(로컬 Mailpit 등)에 MAIL_SMTP_AUTH=true + 빈 MAIL_USERNAME: 연결 직후 실패하고 메일은 한 통도 가지 않는다.
    // 예외가 나므로 MailDispatcher가 "[mail] 발송 실패"로 남기고, 기동 때 MailSettingsReporter가 이 조합을 경고한다
    @Test
    void authEnabledWithoutCredentialsFailsLoudly() {
        JavaMailSenderImpl javaMailSender = new JavaMailSenderImpl();
        javaMailSender.setHost("127.0.0.1");
        javaMailSender.setPort(greenMail.getSmtp().getPort());
        javaMailSender.getJavaMailProperties().setProperty("mail.smtp.auth", "true");
        SmtpEmailSender sender = new SmtpEmailSender(javaMailSender,
                new MailProperties("HR Reward <no-reply@hr-reward.local>", "http://localhost:5173"));

        assertThatThrownBy(() -> sender.send(MailTemplates.verificationCode("user@test.com", "홍길동", "123456", 10)))
                .isInstanceOf(MailAuthenticationException.class);
        assertThat(greenMail.getReceivedMessages()).isEmpty();
        assertThat(MailSettingsReporter.problems(javaMailSender.getUsername(), javaMailSender.getPassword(),
                javaMailSender.getJavaMailProperties())).hasSize(1);
    }
}
