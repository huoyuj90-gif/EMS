package com.ems.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ems.common.api.ErrorCode;
import com.ems.common.api.PageResult;
import com.ems.common.context.UserContext;
import com.ems.common.exception.BizException;
import com.ems.common.security.Role;
import com.ems.common.spi.UserReferenceGuard;
import com.ems.system.dto.UserCreateDTO;
import com.ems.system.dto.UserQuery;
import com.ems.system.dto.UserUpdateDTO;
import com.ems.system.entity.SysDepartment;
import com.ems.system.entity.SysUser;
import com.ems.system.mapper.SysDepartmentMapper;
import com.ems.system.mapper.SysUserMapper;
import com.ems.system.service.UserService;
import com.ems.system.vo.UserRowVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 用户管理实现。约束（《02》3.2）：
 * <ul>
 *   <li>ADMIN / EQUIP_MANAGER 的 dept_id 必须为空；TECHNICIAN / OPERATOR 必须有 dept_id；</li>
 *   <li>is_supervisor 仅对 OPERATOR 有效，其他角色设置即拒绝；</li>
 *   <li>password_hash 只在写库时出现，任何 VO 都不含该字段。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private static final String DEFAULT_PASSWORD = "123456";

    private final SysUserMapper userMapper;
    private final SysDepartmentMapper departmentMapper;
    private final List<UserReferenceGuard> referenceGuards;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Override
    public PageResult<UserRowVO> page(UserQuery query) {
        LambdaQueryWrapper<SysUser> wrapper = Wrappers.<SysUser>lambdaQuery();
        String keyword = trimToNull(query.getKeyword());
        if (keyword != null) {
            wrapper.and(w -> w.like(SysUser::getUsername, keyword).or().like(SysUser::getRealName, keyword));
        }
        String role = trimToNull(query.getRole());
        if (role != null) {
            wrapper.eq(SysUser::getRole, role.toUpperCase());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(SysUser::getDeptId, query.getDeptId());
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysUser::getStatus, query.getStatus());
        }
        wrapper.orderByAsc(SysUser::getId);

        Page<SysUser> page = userMapper.selectPage(
                new Page<>(query.normalizedPageNum(), query.normalizedPageSize()), wrapper);
        Map<Long, String> deptNames = deptNames();
        List<UserRowVO> rows = page.getRecords().stream()
                .map(user -> toRow(user, deptNames))
                .toList();
        return PageResult.of(rows, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public UserRowVO detail(Long id) {
        return toRow(requireUser(id), deptNames());
    }

    @Override
    @Transactional
    public UserRowVO create(UserCreateDTO dto) {
        Role role = parseRole(dto.getRole());
        Long deptId = normalizeDept(role, dto.getDeptId());
        boolean supervisor = Boolean.TRUE.equals(dto.getIsSupervisor());
        validateSupervisor(role, supervisor);

        String username = dto.getUsername().trim();
        if (countByUsername(username) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "登录名已存在：" + username);
        }

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setRealName(dto.getRealName().trim());
        user.setPhone(trimToNull(dto.getPhone()));
        user.setRole(role.name());
        user.setDeptId(deptId);
        user.setIsSupervisor(supervisor ? 1 : 0);
        user.setStatus(1);
        user.setDeleted(0);
        String rawPassword = StringUtils.hasText(dto.getPassword()) ? dto.getPassword() : DEFAULT_PASSWORD;
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.CONFLICT, "登录名已存在：" + username);
        }
        log.info("[user] 新增用户 {}（{}）role={} dept={}", user.getId(), username, role, deptId);
        return toRow(user, deptNames());
    }

    @Override
    @Transactional
    public UserRowVO update(Long id, UserUpdateDTO dto) {
        requireUser(id);
        Role role = parseRole(dto.getRole());
        Long deptId = normalizeDept(role, dto.getDeptId());
        boolean supervisor = Boolean.TRUE.equals(dto.getIsSupervisor());
        validateSupervisor(role, supervisor);

        // dept_id 需要支持置空，故用显式 set 而不是 updateById（后者忽略 null 字段）
        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, id)
                .set(SysUser::getRealName, dto.getRealName().trim())
                .set(SysUser::getPhone, trimToNull(dto.getPhone()))
                .set(SysUser::getRole, role.name())
                .set(SysUser::getDeptId, deptId)
                .set(SysUser::getIsSupervisor, supervisor ? 1 : 0));
        log.info("[user] 修改用户 {} role={} dept={}", id, role, deptId);
        return toRow(requireUser(id), deptNames());
    }

    @Override
    @Transactional
    public void updateStatus(Long id, Integer status) {
        requireUser(id);
        if (Objects.equals(id, UserContext.userId()) && status != null && status == 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不能停用当前登录账号");
        }
        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, id)
                .set(SysUser::getStatus, status));
        log.info("[user] 用户 {} 状态改为 {}", id, status);
    }

    @Override
    @Transactional
    public void resetPassword(Long id) {
        requireUser(id);
        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, id)
                .set(SysUser::getPasswordHash, passwordEncoder.encode(DEFAULT_PASSWORD)));
        log.info("[user] 重置用户 {} 密码", id);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        requireUser(id);
        if (Objects.equals(id, UserContext.userId())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不能删除当前登录账号");
        }
        referenceGuards.forEach(guard -> guard.ensureDeletable(id));
        userMapper.deleteById(id);
        log.info("[user] 逻辑删除用户 {}", id);
    }

    private SysUser requireUser(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        return user;
    }

    private long countByUsername(String username) {
        return userMapper.selectCount(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, username));
    }

    private Role parseRole(String code) {
        try {
            return Role.fromCode(code.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "角色不合法：" + code);
        }
    }

    private Long normalizeDept(Role role, Long deptId) {
        if (role == Role.ADMIN || role == Role.EQUIP_MANAGER) {
            if (deptId != null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "系统管理员与设备管理员不属于车间，请清空所属车间");
            }
            return null;
        }
        if (deptId == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "维修技术员与生产人员必须指定所属车间");
        }
        SysDepartment dept = departmentMapper.selectById(deptId);
        if (dept == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "车间不存在或已删除");
        }
        if (dept.getStatus() != null && dept.getStatus() == 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "所选车间已停用");
        }
        return deptId;
    }

    private void validateSupervisor(Role role, boolean supervisor) {
        if (supervisor && role != Role.OPERATOR) {
            throw new BizException(ErrorCode.BAD_REQUEST, "只有生产人员可以设置为主管");
        }
    }

    private Map<Long, String> deptNames() {
        return departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(SysDepartment::getId, SysDepartment::getName, (a, b) -> a));
    }

    private UserRowVO toRow(SysUser user, Map<Long, String> deptNames) {
        Role role = Role.fromCode(user.getRole());
        return UserRowVO.builder()
                .id(user.getId())
                .username(user.getUsername())
                .realName(user.getRealName())
                .phone(user.getPhone())
                .role(role.name())
                .roleLabel(role.getLabel())
                .deptId(user.getDeptId())
                .deptName(user.getDeptId() == null ? null : deptNames.get(user.getDeptId()))
                .isSupervisor(user.isSupervisorFlag())
                .status(user.getStatus())
                .createdAt(user.getCreatedAt())
                .build();
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
