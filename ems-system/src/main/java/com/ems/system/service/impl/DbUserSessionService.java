package com.ems.system.service.impl;

import com.ems.common.api.ErrorCode;
import com.ems.common.exception.BizException;
import com.ems.common.security.LoginUser;
import com.ems.common.security.Role;
import com.ems.system.entity.SysUser;
import com.ems.system.mapper.SysUserMapper;
import com.ems.system.service.UserSessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 数据库模式的会话复核：每次请求查一次 sys_user（主键查询，代价可忽略）。
 * 停用或删除后 token 立即失效，补足 JWT 无黑名单的缺口（《01》3.1）。
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ems.auth", name = "mode", havingValue = "db", matchIfMissing = true)
public class DbUserSessionService implements UserSessionService {

    private final SysUserMapper userMapper;

    @Override
    public LoginUser verify(LoginUser tokenUser) {
        SysUser user = userMapper.selectById(tokenUser.userId());
        if (user == null || !user.isEnabled()) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "账号已停用或不存在，请重新登录");
        }
        return new LoginUser(user.getId(), user.getUsername(), Role.fromCode(user.getRole()),
                user.getDeptId(), user.isSupervisorFlag());
    }
}
