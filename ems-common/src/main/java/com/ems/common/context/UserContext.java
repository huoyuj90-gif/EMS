package com.ems.common.context;

import com.ems.common.api.ErrorCode;
import com.ems.common.exception.BizException;
import com.ems.common.security.LoginUser;

/**
 * 当前请求的登录用户上下文（ThreadLocal）。必须在请求结束时 clear，避免线程池复用导致串号。
 */
public final class UserContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(LoginUser user) {
        HOLDER.set(user);
    }

    public static LoginUser get() {
        return HOLDER.get();
    }

    public static LoginUser require() {
        LoginUser user = HOLDER.get();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return user;
    }

    public static Long userId() {
        return require().userId();
    }

    public static Long deptId() {
        return require().deptId();
    }

    public static boolean isSupervisor() {
        return require().supervisor();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
