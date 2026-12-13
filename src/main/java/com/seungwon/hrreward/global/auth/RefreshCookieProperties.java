package com.seungwon.hrreward.global.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 리프레시 토큰 쿠키 설정.
 *
 * @param secure Secure 속성. 기본 true. http://localhost는 Chrome·Firefox가 안전한 출처로 보므로 로컬에서도 켜 둔다.
 *               휴대폰으로 LAN IP(http://192.168.x.x)에 접속해 볼 때 등만 false로 끈다 (운영에서는 절대 끄지 않음)
 */
@ConfigurationProperties(prefix = "app.auth.refresh-cookie")
public record RefreshCookieProperties(boolean secure) {
}
