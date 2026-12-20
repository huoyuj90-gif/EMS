package com.ems.application.security;

import com.ems.common.api.ErrorCode;
import com.ems.common.context.UserContext;
import com.ems.common.exception.BizException;
import com.ems.common.security.JwtUtil;
import com.ems.common.security.LoginUser;
import com.ems.common.security.Role;
import com.ems.system.service.UserSessionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtAuthInterceptorTest {

    private static final String SECRET = "ems-dev-secret-key-should-be-long-enough-32bytes";

    private final JwtUtil jwtUtil = new JwtUtil(SECRET, Duration.ofHours(12));

    /** 默认会话复核：原样放行（演示模式行为） */
    private final UserSessionService passthrough = tokenUser -> tokenUser;

    private final JwtAuthInterceptor interceptor = new JwtAuthInterceptor(jwtUtil, passthrough);

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void missingTokenShouldReturn401() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/me");

        assertThatThrownBy(() -> interceptor.preHandle(request, new MockHttpServletResponse(), anyHandler()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED.getCode());
    }

    @Test
    void malformedHeaderShouldReturn401() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/me");
        request.addHeader("Authorization", "Token abc");

        assertThatThrownBy(() -> interceptor.preHandle(request, new MockHttpServletResponse(), anyHandler()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED.getCode());
    }

    @Test
    void validTokenShouldPopulateUserContext() throws Exception {
        String token = jwtUtil.issue(new LoginUser(3L, "tech01", Role.TECHNICIAN, 3L, false));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/me");
        request.addHeader("Authorization", "Bearer " + token);

        boolean passed = interceptor.preHandle(request, new MockHttpServletResponse(), anyHandler());

        assertThat(passed).isTrue();
        assertThat(UserContext.get()).isNotNull();
        assertThat(UserContext.get().username()).isEqualTo("tech01");
    }

    @Test
    void disabledAccountShouldBeRejectedBySessionCheck() throws Exception {
        String token = jwtUtil.issue(new LoginUser(6L, "sup01", Role.OPERATOR, 1L, true));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/me");
        request.addHeader("Authorization", "Bearer " + token);

        AtomicBoolean checked = new AtomicBoolean(false);
        UserSessionService disabled = tokenUser -> {
            checked.set(true);
            throw new BizException(ErrorCode.UNAUTHORIZED, "账号已停用或不存在，请重新登录");
        };
        JwtAuthInterceptor guarded = new JwtAuthInterceptor(jwtUtil, disabled);

        assertThatThrownBy(() -> guarded.preHandle(request, new MockHttpServletResponse(), anyHandler()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED.getCode());
        assertThat(checked).isTrue();
        assertThat(UserContext.get()).isNull();
    }

    @Test
    void nonControllerHandlerShouldBeIgnored() throws Exception {
        assertThat(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), new Object()))
                .isTrue();
    }

    private HandlerMethod anyHandler() throws NoSuchMethodException {
        return new HandlerMethod(new Object(), Object.class.getMethod("toString"));
    }

    @Test
    void afterCompletionShouldClearUserContext() {
        UserContext.set(new LoginUser(1L, "admin", Role.ADMIN, null, false));

        interceptor.afterCompletion(new MockHttpServletRequest(), new MockHttpServletResponse(), new Object(), null);

        assertThat(UserContext.get()).isNull();
    }
}
