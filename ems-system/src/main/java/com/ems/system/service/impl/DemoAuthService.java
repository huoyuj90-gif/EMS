package com.ems.system.service.impl;

import com.ems.common.api.ErrorCode;
import com.ems.common.context.UserContext;
import com.ems.common.exception.BizException;
import com.ems.common.security.JwtUtil;
import com.ems.common.security.LoginUser;
import com.ems.common.security.Role;
import com.ems.system.config.AuthProperties;
import com.ems.system.dto.ChangePasswordDTO;
import com.ems.system.dto.LoginDTO;
import com.ems.system.service.AuthService;
import com.ems.system.vo.LoginVO;
import com.ems.system.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.Objects;

/**
 * 演示模式认证（仅 dev）：账号来自 ems.auth.demo-users，不查库。
 * 用于 M0「可启动、可登录占位」，M1 的 T07 完成后由 DbAuthService 承接真实校验。
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ems.auth", name = "mode", havingValue = "demo")
public class DemoAuthService implements AuthService {

    private final AuthProperties authProperties;
    private final JwtUtil jwtUtil;

    @Override
    public LoginVO login(LoginDTO dto) {
        AuthProperties.DemoUser demoUser = authProperties.getDemoUsers().stream()
                .filter(u -> Objects.equals(u.getUsername(), dto.getUsername()))
                .findFirst()
                .orElseThrow(() -> new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误"));

        if (!Objects.equals(demoUser.getPassword(), dto.getPassword())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }

        LoginUser loginUser = new LoginUser(
                demoUser.getId(),
                demoUser.getUsername(),
                Role.fromCode(demoUser.getRole()),
                demoUser.getDeptId(),
                Boolean.TRUE.equals(demoUser.getSupervisor()));

        return new LoginVO(jwtUtil.issue(loginUser), toVO(demoUser));
    }

    @Override
    public UserVO currentUser() {
        LoginUser current = UserContext.require();
        return authProperties.getDemoUsers().stream()
                .filter(u -> Objects.equals(u.getId(), current.userId()))
                .findFirst()
                .map(this::toVO)
                .orElseGet(() -> UserVO.builder()
                        .id(current.userId())
                        .username(current.username())
                        .realName(current.username())
                        .role(current.role().name())
                        .roleLabel(current.role().getLabel())
                        .deptId(current.deptId())
                        .isSupervisor(current.supervisor())
                        .build());
    }

    @Override
    public void changePassword(ChangePasswordDTO dto) {
        throw new BizException(ErrorCode.BAD_REQUEST, "演示模式不支持修改密码，请切换数据库模式或由管理员重置");
    }

    private UserVO toVO(AuthProperties.DemoUser demoUser) {
        Role role = Role.fromCode(demoUser.getRole());
        return UserVO.builder()
                .id(demoUser.getId())
                .username(demoUser.getUsername())
                .realName(demoUser.getRealName())
                .role(role.name())
                .roleLabel(role.getLabel())
                .deptId(demoUser.getDeptId())
                .deptName(demoUser.getDeptName())
                .isSupervisor(Boolean.TRUE.equals(demoUser.getSupervisor()))
                .build();
    }
}
