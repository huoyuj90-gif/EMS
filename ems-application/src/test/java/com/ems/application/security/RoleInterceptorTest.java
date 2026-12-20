package com.ems.application.security;

import com.ems.common.api.ErrorCode;
import com.ems.common.context.UserContext;
import com.ems.common.exception.BizException;
import com.ems.common.security.LoginUser;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoleInterceptorTest {

    private final RoleInterceptor interceptor = new RoleInterceptor();

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void methodWithoutAnnotationShouldPass() throws Exception {
        HandlerMethod handler = handlerOf("open");

        assertThat(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), handler)).isTrue();
    }

    @Test
    void roleMismatchShouldReturn403() throws Exception {
        UserContext.set(new LoginUser(5L, "op01", Role.OPERATOR, 1L, false));

        assertThatThrownBy(() -> interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(),
                handlerOf("adminOnly")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getCode())
                .isEqualTo(ErrorCode.FORBIDDEN.getCode());
    }

    @Test
    void roleMatchShouldPass() throws Exception {
        UserContext.set(new LoginUser(1L, "admin", Role.ADMIN, null, false));

        assertThat(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(),
                handlerOf("adminOnly"))).isTrue();
    }

    @Test
    void multiRoleShouldAcceptAnyOfThem() throws Exception {
        UserContext.set(new LoginUser(2L, "equip", Role.EQUIP_MANAGER, null, false));

        assertThat(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(),
                handlerOf("managerOrAdmin"))).isTrue();
    }

    private HandlerMethod handlerOf(String methodName) throws NoSuchMethodException {
        return new HandlerMethod(new DummyController(), DummyController.class.getMethod(methodName));
    }

    /** 仅用于验证注解解析，不注册为接口。 */
    static class DummyController {

        public void open() {
        }

        @RequireRole(Role.ADMIN)
        public void adminOnly() {
        }

        @RequireRole({Role.ADMIN, Role.EQUIP_MANAGER})
        public void managerOrAdmin() {
        }
    }
}
