package com.seungwon.hrreward.global.mail;

import com.seungwon.hrreward.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MailDispatcherTest {

    private static final MailMessage MESSAGE = new MailMessage("user@test.com", "제목", "<p>secret-code</p>");

    @Autowired
    private MailDispatcher mailDispatcher;

    @Autowired
    private RecordingEmailSender emailSender;

    @Autowired
    private TransactionTemplate transactionTemplate;

    // 가입하는 다른 테스트가 인증 코드 메일을 남겨 둘 수 있어 시작할 때도 비운다
    @BeforeEach
    @AfterEach
    void clearMails() {
        emailSender.clear();
    }

    @Test
    void sendsImmediatelyOutsideTransaction() {
        mailDispatcher.send(MESSAGE);

        assertThat(emailSender.sent()).containsExactly(MESSAGE);
    }

    @Test
    void sendsOnlyAfterCommit() {
        transactionTemplate.executeWithoutResult(status -> {
            mailDispatcher.send(MESSAGE);
            assertThat(emailSender.sent()).isEmpty();
        });

        assertThat(emailSender.sent()).containsExactly(MESSAGE);
    }

    @Test
    void doesNotSendWhenTransactionRollsBack() {
        transactionTemplate.executeWithoutResult(status -> {
            mailDispatcher.send(MESSAGE);
            status.setRollbackOnly();
        });

        assertThat(emailSender.sent()).isEmpty();
    }

    @Test
    void sendFailureIsNotPropagated() {
        emailSender.failing(true);

        assertThatCode(() -> mailDispatcher.send(MESSAGE)).doesNotThrowAnyException();
    }

    @Test
    void toStringHidesBodyAndMasksRecipient() {
        assertThat(MESSAGE.toString()).doesNotContain("secret-code").doesNotContain("user@").contains("u***@test.com");
    }
}
