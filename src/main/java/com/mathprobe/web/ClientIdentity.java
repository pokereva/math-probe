package com.mathprobe.web;

import com.mathprobe.common.ClientIds;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;

/**
 * 浏览器身份识别：没有登录体系，用一枚长期 Cookie 把"同一个人的测评历史"串起来。
 *
 * <p>优先级：请求头 X-Client-Id（前端首次生成后随请求携带）→ Cookie → 匿名。
 * 首次访问时下发 Cookie，下次打开页面无需前端再传。标识符只用于数据归属，不包含任何个人信息。</p>
 *
 * @author mathprobe
 */
@Component
public class ClientIdentity {

    /** 前端携带身份的请求头。 */
    public static final String HEADER = "X-Client-Id";

    /** Cookie 名。 */
    public static final String COOKIE = "mp_client";

    /** Cookie 有效期：一年。 */
    private static final int MAX_AGE_SECONDS = 365 * 24 * 3600;

    /**
     * 解析当前请求的身份标识。
     *
     * @param request 请求
     * @return 身份标识，绝不返回 null
     */
    public String resolve(HttpServletRequest request) {
        String header = request.getHeader(HEADER);
        if (header != null) {
            String normalized = ClientIds.resolve(header);
            if (!ClientIds.ANONYMOUS.equals(normalized)) {
                return normalized;
            }
        }
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (COOKIE.equals(cookie.getName())) {
                    String normalized = ClientIds.resolve(cookie.getValue());
                    if (!ClientIds.ANONYMOUS.equals(normalized)) {
                        return normalized;
                    }
                }
            }
        }
        return ClientIds.ANONYMOUS;
    }

    /**
     * 首次访问时下发身份 Cookie。
     *
     * @param request  请求
     * @param response 响应
     */
    public void remember(HttpServletRequest request, HttpServletResponse response) {
        if (response == null) {
            return;
        }
        Cookie[] cookies = request.getCookies();
        if (cookies != null && containsClientCookie(cookies)) {
            return;
        }
        Cookie cookie = new Cookie(COOKIE, ClientIds.newClientId());
        cookie.setPath("/");
        cookie.setMaxAge(MAX_AGE_SECONDS);
        cookie.setHttpOnly(false);
        response.addCookie(cookie);
    }

    private static boolean containsClientCookie(Cookie[] cookies) {
        for (Cookie cookie : cookies) {
            if (COOKIE.equals(cookie.getName())) {
                return true;
            }
        }
        return false;
    }
}
