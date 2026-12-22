package com.seungwon.hrreward.global.mail;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

// 기동할 때 메일을 어디로 보내는지(SMTP 주소·인증 사용 여부)를 한 줄 남기고, 모든 발송이 실패할 설정이면 경고한다.
// 발송은 별도 스레드에서 하고 실패해도 API는 정상 응답하므로, 설정 실수는 이 로그가 없으면 "보냈다는데 안 왔다"로만 드러난다.
// 비밀번호·사용자 이름 값은 남기지 않는다 (사용자 이름은 있는지만)
@Slf4j
@Component
@RequiredArgsConstructor
public class MailSettingsReporter {

    private final JavaMailSender mailSender;

    @EventListener(ApplicationReadyEvent.class)
    public void report() {
        if (!(mailSender instanceof JavaMailSenderImpl impl)) {
            return;
        }
        log.info("[mail] SMTP {}:{} (auth={}, starttls={}, username={})", impl.getHost(), impl.getPort(),
                isTrue(impl.getJavaMailProperties(), "mail.smtp.auth"),
                isTrue(impl.getJavaMailProperties(), "mail.smtp.starttls.enable"),
                isBlank(impl.getUsername()) ? "없음" : "있음");
        for (String problem : problems(impl.getUsername(), impl.getPassword(), impl.getJavaMailProperties())) {
            log.warn("[mail] {}", problem);
        }
    }

    // 모든 메일 발송이 실패하는 설정 조합
    static List<String> problems(String username, String password, Properties javaMailProperties) {
        List<String> problems = new ArrayList<>();
        if (isTrue(javaMailProperties, "mail.smtp.auth") && (isBlank(username) || isBlank(password))) {
            problems.add("MAIL_SMTP_AUTH=true인데 MAIL_USERNAME 또는 MAIL_PASSWORD가 비어 있어 모든 메일 발송이 실패합니다. "
                    + "로컬(Mailpit)은 MAIL_SMTP_AUTH=false로, 운영은 SMTP 계정을 넣으세요");
        }
        return problems;
    }

    private static boolean isTrue(Properties properties, String key) {
        return Boolean.parseBoolean(properties.getProperty(key, "false").trim());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
