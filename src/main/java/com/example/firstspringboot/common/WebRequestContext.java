package com.example.firstspringboot.common;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 从当前 HTTP 请求上下文取请求信息的统一入口，替代各业务类里的重复实现。
 */
public final class WebRequestContext {

    private WebRequestContext() {
    }

    /**
     * 取直连客户端 IP（RemoteAddr）。经可信反向代理部署时的真实来源识别
     * 属部署层职责（转发头处理），见 docs/deployment.md；业务代码不做转发头解析，
     * 避免被伪造头绕过限流。
     */
    public static String clientIp() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (!(attrs instanceof ServletRequestAttributes servletAttrs)) {
            throw new IllegalStateException("当前不在 HTTP 请求上下文中");
        }

        return servletAttrs.getRequest().getRemoteAddr();
    }
}
