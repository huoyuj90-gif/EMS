package com.ems.application.security;

import com.ems.common.api.ErrorCode;
import com.ems.common.context.UserContext;
import com.ems.common.exception.BizException;
import com.ems.common.security.JwtUtil;
import com.ems.common.security.LoginUser;
import com.ems.system.service.UserSessionService;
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
 * T07：解析后再由 {@link UserSessionService} 复核数据库状态，账号被停用 / 删除时下一次请求即 401，
 * 补足 JWT 无黑名单的缺口。
 */
@Component
@RequiredArgsConstructor
public class JwtAuthInterceptor implements HandlerInterceptor {

    private static final String HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtUtil jwtUtil;
    private final UserSessionService userSessionService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }
        String header = request.getHeader(HEADER);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        LoginUser tokenUser = jwtUtil.parse(header.substring(BEARER_PREFIX.length()).trim());
        UserContext.set(userSessionService.verify(tokenUser));
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }
}
