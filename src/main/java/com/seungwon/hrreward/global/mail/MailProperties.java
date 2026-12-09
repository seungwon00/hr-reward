package com.seungwon.hrreward.global.mail;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// from: 보내는 사람 ("이름 <주소>" 형식 가능), webBaseUrl: 메일 속 링크의 웹 주소 (끝 / 없이)
@Validated
@ConfigurationProperties("app.mail")
public record MailProperties(@NotBlank String from, @NotBlank String webBaseUrl) {
}
