package com.seungwon.hrreward.global.mail;

import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class MailSettingsReporterTest {

    @Test
    void authWithoutCredentialsIsReported() {
        assertThat(MailSettingsReporter.problems(null, null, props("true")))
                .singleElement().asString().contains("MAIL_SMTP_AUTH=true").contains("MAIL_USERNAME");
        assertThat(MailSettingsReporter.problems("", "", props("true"))).hasSize(1);
        assertThat(MailSettingsReporter.problems("user", " ", props(" true "))).hasSize(1);
    }

    @Test
    void validSettingsAreNotReported() {
        // Mailpit (로컬)
        assertThat(MailSettingsReporter.problems("", "", props("false"))).isEmpty();
        assertThat(MailSettingsReporter.problems(null, null, new Properties())).isEmpty();
        // 운영 SMTP
        assertThat(MailSettingsReporter.problems("user", "app-password", props("true"))).isEmpty();
    }

    private static Properties props(String auth) {
        Properties properties = new Properties();
        properties.setProperty("mail.smtp.auth", auth);
        return properties;
    }
}
