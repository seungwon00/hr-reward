package com.seungwon.hrreward.global.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

// 클라이언트 IP는 반드시 여기서만 구한다 (getRemoteAddr()·X-Forwarded-For를 다른 곳에서 직접 읽지 말 것).
// 프록시(Cloudflare Tunnel, Nginx) 뒤에서는 그대로 두면 모든 요청이 프록시 주소로 보인다.
// 실제 IP로 바꾸는 일은 Tomcat RemoteIpValve가 "신뢰하는 프록시가 보낸 X-Forwarded-For만" 반영해서 해 준다:
//   server.forward-headers-strategy=native, server.tomcat.remoteip.internal-proxies=<프록시 주소 정규식>
// 그래서 배포 때는 코드가 아니라 설정만 바꾼다. 자세한 내용은 docs/design/account-recovery.md "배포 시 확인"
@Component
public class ClientIpResolver {

    public String resolve(HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}
