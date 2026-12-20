package com.ems.application.security;

import com.ems.common.api.ErrorCode;
import com.ems.common.context.UserContext;
import com.ems.common.exception.BizException;
import com.ems.common.security.LoginUser;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;

/**
 * 接口级角色校验：读取 @RequireRole（方法优先，其次类），多个角色之间「任意一个命中即可」，
 * 不满足抛 403。数据范围与归属校验在 Service 层完成（见《01》3.2）。
 */
@Component
public class RoleInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        RequireRole requireRole = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getMethod(), RequireRole.class);
        if (requireRole == null) {
            requireRole = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), RequireRole.class);
        }
        if (requireRole == null) {
            return true;
        }
        LoginUser loginUser = UserContext.require();
        boolean allowed = Arrays.stream(requireRole.value()).anyMatch(role -> role == loginUser.role());
        if (!allowed) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        return true;
    }
}
