package com.ems.application.security;

import com.ems.common.api.ErrorCode;
import com.ems.common.context.UserContext;
import com.ems.common.exception.BizException;
import com.ems.common.security.JwtUtil;
import com.ems.common.security.LoginUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * JWT 认证拦截器：解析 Authorization: Bearer &lt;token&gt;，写入 UserContext，请求结束清理。
 * <p>
 * 失败语义：无 token / token 非法或过期 → 401（抛 BizException 由 GlobalExceptionHandler 转成响应体）。
 * TODO(M1/T07)：按 userId 查一次 sys_user，status=0 直接 401，作为无黑名单场景的吊销兜底。
 */
@Component
@RequiredArgsConstructor
public class JwtAuthInterceptor implements HandlerInterceptor {

    private static final String HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtUtil jwtUtil;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }
        String header = request.getHeader(HEADER);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        LoginUser loginUser = jwtUtil.parse(header.substring(BEARER_PREFIX.length()).trim());
        UserContext.set(loginUser);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }
}
