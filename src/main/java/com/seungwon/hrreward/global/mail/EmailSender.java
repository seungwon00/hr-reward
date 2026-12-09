package com.seungwon.hrreward.global.mail;

// 실제 발송 수단. 운영·로컬은 SMTP, 테스트는 메모리에 쌓는 구현으로 바꾼다
public interface EmailSender {

    void send(MailMessage message);
}
