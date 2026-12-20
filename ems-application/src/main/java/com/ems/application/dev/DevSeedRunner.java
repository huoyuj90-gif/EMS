package com.ems.application.dev;

import com.ems.system.entity.SysDepartment;
import com.ems.system.entity.SysUser;
import com.ems.system.mapper.SysDepartmentMapper;
import com.ems.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 开发期最小种子数据：2 个车间 + 维修班组 + 7 个演示账号（密码统一 123456）。
 * 仅在 dev + 数据库模式生效；sys_user 已有数据时跳过，可重复执行。
 * 完整种子（设备、备件、排班、历史工单）见 M4 的 T56。
 */
@Slf4j
@Component
@Profile("dev")
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ems.auth", name = "mode", havingValue = "db")
public class DevSeedRunner implements ApplicationRunner {

    private static final String DEFAULT_PASSWORD = "123456";

    private final SysDepartmentMapper departmentMapper;
    private final SysUserMapper userMapper;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @Override
    public void run(ApplicationArguments args) {
        try {
            if (userMapper.selectCount(null) > 0) {
                log.info("[dev-seed] sys_user 已有数据，跳过初始化");
                return;
            }
            Long dept1 = ensureDepartment("一车间", "D01", 1);
            Long dept2 = ensureDepartment("二车间", "D02", 2);
            Long repairDept = ensureDepartment("维修班组", "D09", 9);

            createUser("admin", "张管理", "ADMIN", null, false, 1L);
            createUser("equip", "王管理", "EQUIP_MANAGER", null, false, 2L);
            createUser("tech01", "李维修", "TECHNICIAN", repairDept, false, 3L);
            createUser("tech02", "赵维修", "TECHNICIAN", repairDept, false, 4L);
            createUser("op01", "陈生产", "OPERATOR", dept1, false, 5L);
            createUser("sup01", "刘主管", "OPERATOR", dept1, true, 6L);
            createUser("op02", "周生产", "OPERATOR", dept2, false, 7L);
            log.info("[dev-seed] 演示账号已初始化：admin / equip / tech01 / tech02 / op01 / sup01 / op02，密码 123456");
            log.info("[dev-seed] 车间：一车间={} 二车间={} 维修班组={}", dept1, dept2, repairDept);
        } catch (Exception ex) {
            log.warn("[dev-seed] 初始化跳过（数据库不可用或结构缺失）：{}", ex.getMessage());
        }
    }

    private Long ensureDepartment(String name, String code, int sortOrder) {
        SysDepartment existing = departmentMapper.selectOne(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<SysDepartment>lambdaQuery()
                        .eq(SysDepartment::getCode, code)
                        .last("LIMIT 1"));
        if (existing != null) {
            return existing.getId();
        }
        SysDepartment dept = new SysDepartment();
        dept.setName(name);
        dept.setCode(code);
        dept.setSortOrder(sortOrder);
        dept.setStatus(1);
        dept.setDeleted(0);
        departmentMapper.insert(dept);
        return dept.getId();
    }

    private void createUser(String username, String realName, String role, Long deptId, boolean supervisor, Long id) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setPasswordHash(encoder.encode(DEFAULT_PASSWORD));
        user.setRealName(realName);
        user.setRole(role);
        user.setDeptId(deptId);
        user.setIsSupervisor(supervisor ? 1 : 0);
        user.setStatus(1);
        user.setDeleted(0);
        userMapper.insert(user);
    }
}
