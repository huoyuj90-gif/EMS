package com.ems.system.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ems.common.api.ErrorCode;
import com.ems.common.context.UserContext;
import com.ems.common.exception.BizException;
import com.ems.common.security.JwtUtil;
import com.ems.common.security.LoginUser;
import com.ems.common.security.Role;
import com.ems.system.dto.ChangePasswordDTO;
import com.ems.system.dto.LoginDTO;
import com.ems.system.entity.SysDepartment;
import com.ems.system.entity.SysUser;
import com.ems.system.mapper.SysDepartmentMapper;
import com.ems.system.mapper.SysUserMapper;
import com.ems.system.service.AuthService;
import com.ems.system.vo.LoginVO;
import com.ems.system.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 数据库模式认证：查 sys_user + BCrypt 校验，停用账号拒绝登录。
 * 每次请求的用户停用校验由 JwtAuthInterceptor 完成（见《01》3.1 的兜底策略）。
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ems.auth", name = "mode", havingValue = "db", matchIfMissing = true)
public class DbAuthService implements AuthService {

    private final SysUserMapper userMapper;
    private final SysDepartmentMapper departmentMapper;
    private final JwtUtil jwtUtil;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Override
    public LoginVO login(LoginDTO dto) {
        SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, dto.getUsername())
                .last("LIMIT 1"));

        // 账号不存在与密码错误返回同一提示，避免账号枚举
        if (user == null || !passwordEncoder.matches(dto.getPassword(), user.getPasswordHash())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        if (!user.isEnabled()) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "账号已停用，请联系管理员");
        }

        LoginUser loginUser = new LoginUser(
                user.getId(),
                user.getUsername(),
                Role.fromCode(user.getRole()),
                user.getDeptId(),
                user.isSupervisorFlag());

        return new LoginVO(jwtUtil.issue(loginUser), toVO(user));
    }

    @Override
    public UserVO currentUser() {
        SysUser user = userMapper.selectById(UserContext.require().userId());
        if (user == null || !user.isEnabled()) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "账号已停用或不存在");
        }
        return toVO(user);
    }

    @Override
    @Transactional
    public void changePassword(ChangePasswordDTO dto) {
        SysUser user = userMapper.selectById(UserContext.require().userId());
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        if (!passwordEncoder.matches(dto.getOldPassword(), user.getPasswordHash())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "原密码不正确");
        }
        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setPasswordHash(passwordEncoder.encode(dto.getNewPassword()));
        userMapper.updateById(update);
    }

    private UserVO toVO(SysUser user) {
        Role role = Role.fromCode(user.getRole());
        return UserVO.builder()
                .id(user.getId())
                .username(user.getUsername())
                .realName(user.getRealName())
                .role(role.name())
                .roleLabel(role.getLabel())
                .deptId(user.getDeptId())
                .deptName(deptName(user.getDeptId()))
                .isSupervisor(user.isSupervisorFlag())
                .build();
    }

    private String deptName(Long deptId) {
        if (deptId == null) {
            return null;
        }
        SysDepartment dept = departmentMapper.selectById(deptId);
        return dept == null ? null : dept.getName();
    }
}
