package com.seungwon.hrreward.global.mail;

import com.seungwon.hrreward.global.async.BackgroundTaskRunner;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

// 메일은 항상 이 클래스로 보낸다.
// - 트랜잭션 안에서 부르면 커밋된 뒤에만 보낸다 (롤백되면 보내지 않음)
// - 발송은 별도 스레드에서 하고, 실패는 로그만 남긴다 (사용자 응답에 영향 없음, 재시도 없음)
@Component
@RequiredArgsConstructor
public class MailDispatcher {

    private final EmailSender emailSender;
    private final BackgroundTaskRunner backgroundTaskRunner;

    public void send(MailMessage message) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatch(message);
                }
            });
            return;
        }
        dispatch(message);
    }

    private void dispatch(MailMessage message) {
        backgroundTaskRunner.run("send " + message, () -> emailSender.send(message));
    }
}
