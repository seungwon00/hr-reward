package com.seungwon.hrreward.global.mail;

import com.seungwon.hrreward.global.async.BackgroundTaskRunner;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

// 메일은 항상 이 클래스로 보낸다.
// - 트랜잭션 안에서 부르면 커밋된 뒤에만 보낸다 (롤백되면 보내지 않음)
// - 발송은 별도 스레드에서 하고, 실패는 로그만 남긴다 (사용자 응답에 영향 없음, 재시도 없음)
// - 보냄·실패·건너뜀을 메일마다 한 줄씩 남긴다: API는 항상 성공으로 응답하므로 "보냈다는데 안 왔다"를 로그로 추적한다.
//   받는 주소는 가리고 본문(코드·링크)은 남기지 않는다 (MailMessage.toString)
@Slf4j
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

                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        log.info("[mail] 트랜잭션이 커밋되지 않아 보내지 않음: {}", message);
                    }
                }
            });
            return;
        }
        dispatch(message);
    }

    private void dispatch(MailMessage message) {
        backgroundTaskRunner.run("send " + message, () -> {
            try {
                emailSender.send(message);
            } catch (RuntimeException e) {
                log.warn("[mail] 발송 실패: {} - {}", message, NestedExceptionUtils.getMostSpecificCause(e).toString(), e);
                return;
            }
            log.info("[mail] 보냄: {}", message);
        });
    }
}
