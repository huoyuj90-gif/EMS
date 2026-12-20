package com.ems.system.service.impl;

import com.ems.common.security.LoginUser;
import com.ems.system.service.UserSessionService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 演示模式（不查库）的会话复核：没有数据库就没有「停用」概念，原样返回 token 中的用户。
 */
@Service
@ConditionalOnProperty(prefix = "ems.auth", name = "mode", havingValue = "demo")
public class DemoUserSessionService implements UserSessionService {

    @Override
    public LoginUser verify(LoginUser tokenUser) {
        return tokenUser;
    }
}
