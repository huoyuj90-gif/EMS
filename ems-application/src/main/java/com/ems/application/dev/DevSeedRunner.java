package com.ems.application.dev;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ems.common.enums.EquipmentStatus;
import com.ems.equipment.entity.EqCategory;
import com.ems.equipment.entity.EqEquipment;
import com.ems.equipment.entity.EqLocation;
import com.ems.equipment.mapper.EqCategoryMapper;
import com.ems.equipment.mapper.EqEquipmentMapper;
import com.ems.equipment.mapper.EqLocationMapper;
import com.ems.schedule.entity.SchDuty;
import com.ems.schedule.mapper.SchDutyMapper;
import com.ems.system.entity.SysDepartment;
import com.ems.system.entity.SysDictItem;
import com.ems.system.entity.SysUser;
import com.ems.system.mapper.SysDepartmentMapper;
import com.ems.system.mapper.SysDictItemMapper;
import com.ems.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * 开发期种子数据（幂等，仅在 dev + 数据库模式生效）：
 * <ol>
 *   <li>3 个车间 / 维修班组 + 7 个演示账号（密码 123456）；</li>
 *   <li>1 个厂区、3 条产线、3 个分类、12 台设备（M1 台账可直接演示）。</li>
 * </ol>
 * 完整演示数据（设备锁、排班、历史工单）属 M4 的 T56。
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
    private final SysDictItemMapper dictItemMapper;
    private final EqLocationMapper locationMapper;
    private final EqCategoryMapper categoryMapper;
    private final EqEquipmentMapper equipmentMapper;
    private final SchDutyMapper dutyMapper;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @Override
    public void run(ApplicationArguments args) {
        try {
            seedUsers();
            seedEquipmentMaster();
            seedDicts();
            seedDutyPlan();
        } catch (Exception ex) {
            log.warn("[dev-seed] 初始化跳过（数据库不可用或结构缺失）", ex);
        }
    }

    // ------------------------------------------------------------------ 用户

    private void seedUsers() {
        if (userMapper.selectCount(null) > 0) {
            log.info("[dev-seed] sys_user 已有数据，跳过用户初始化");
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
    }

    private Long ensureDepartment(String name, String code, int sortOrder) {
        SysDepartment existing = departmentMapper.selectOne(
                Wrappers.<SysDepartment>lambdaQuery().eq(SysDepartment::getCode, code).last("LIMIT 1"));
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

    // --------------------------------------------------------------- 业务字典

    /**
     * 只种可配置业务字典（《02》3.3）：故障类型供 M3 报修单下拉使用，备件单位供 M4 备件台账使用。
     * 状态机枚举不放这里，由 /api/meta/enums 下发。
     */
    private void seedDicts() {
        ensureDictItem("fault_type", "故障类型", "MECH", "机械故障", 1);
        ensureDictItem("fault_type", "故障类型", "ELEC", "电气故障", 2);
        ensureDictItem("fault_type", "故障类型", "PNEU", "气动故障", 3);
        ensureDictItem("fault_type", "故障类型", "PROG", "程序异常", 4);
        ensureDictItem("part_unit", "备件单位", "PIECE", "个", 1);
        ensureDictItem("part_unit", "备件单位", "SET", "套", 2);
        ensureDictItem("part_unit", "备件单位", "METER", "米", 3);
        ensureDictItem("part_unit", "备件单位", "LITER", "升", 4);
        log.info("[dev-seed] 业务字典已就绪：fault_type(4) / part_unit(4)");
    }

    private void ensureDictItem(String typeCode, String typeName, String itemCode, String itemLabel, int sortOrder) {
        SysDictItem existing = dictItemMapper.selectOne(Wrappers.<SysDictItem>lambdaQuery()
                .eq(SysDictItem::getTypeCode, typeCode)
                .eq(SysDictItem::getItemCode, itemCode)
                .last("LIMIT 1"));
        if (existing != null) {
            return;
        }
        SysDictItem item = new SysDictItem();
        item.setTypeCode(typeCode);
        item.setTypeName(typeName);
        item.setItemCode(itemCode);
        item.setItemLabel(itemLabel);
        item.setSortOrder(sortOrder);
        item.setStatus(1);
        dictItemMapper.insert(item);
    }

    // --------------------------------------------------------------- 设备台账

    private void seedEquipmentMaster() {
        if (equipmentMapper.selectCount(null) > 0) {
            log.info("[dev-seed] eq_equipment 已有数据，跳过设备台账初始化");
            return;
        }
        SysDepartment dept1 = departmentByCode("D01");
        SysDepartment dept2 = departmentByCode("D02");
        if (dept1 == null || dept2 == null) {
            log.warn("[dev-seed] 缺少车间 D01/D02，跳过设备台账初始化");
            return;
        }

        Long plant = ensureLocation(0L, 1, "一号厂区", "PL01", 1);
        Long workshop1 = ensureLocation(plant, 2, "一车间", "D01", 1);
        Long workshop2 = ensureLocation(plant, 2, "二车间", "D02", 2);
        Long line1 = ensureLocation(workshop1, 3, "精密加工线", "D01-L1", 1);
        Long line2 = ensureLocation(workshop1, 3, "冲压线", "D01-L2", 2);
        Long line3 = ensureLocation(workshop2, 3, "装配线", "D02-L1", 1);

        Long cnc = ensureCategory("数控机床", "CNC", 1);
        Long press = ensureCategory("冲压设备", "PRESS", 2);
        Long assy = ensureCategory("装配设备", "ASSY", 3);

        createEquipment("CNC 加工中心", cnc, line1, dept1.getId(), "EQ-CNC-0001",
                "VMC-1160", "海天精工", LocalDate.of(2022, 5, 10), EquipmentStatus.RUNNING);
        createEquipment("数控车床", cnc, line1, dept1.getId(), "EQ-CNC-0002",
                "CK6150", "沈阳机床", LocalDate.of(2021, 9, 1), EquipmentStatus.RUNNING);
        createEquipment("数控磨床", cnc, line1, dept1.getId(), "EQ-CNC-0003",
                "MK1320", "无锡机床", LocalDate.of(2020, 3, 18), EquipmentStatus.STOPPED);
        createEquipment("CNC 钻攻中心", cnc, line1, dept1.getId(), "EQ-CNC-0004",
                "T-500", "兄弟机械", LocalDate.of(2023, 2, 6), EquipmentStatus.RUNNING);

        createEquipment("400T 冲压机", press, line2, dept1.getId(), "EQ-PRESS-0001",
                "JH21-400", "扬锻", LocalDate.of(2019, 11, 20), EquipmentStatus.RUNNING);
        createEquipment("250T 冲压机", press, line2, dept1.getId(), "EQ-PRESS-0002",
                "JH21-250", "扬锻", LocalDate.of(2018, 7, 12), EquipmentStatus.RUNNING);
        createEquipment("液压剪板机", press, line2, dept1.getId(), "EQ-PRESS-0003",
                "QC12Y-8x3200", "南通恒力", LocalDate.of(2017, 4, 25), EquipmentStatus.RUNNING);
        createEquipment("数控折弯机", press, line2, dept1.getId(), "EQ-PRESS-0004",
                "WC67K-100T", "南通恒力", LocalDate.of(2021, 6, 30), EquipmentStatus.RUNNING);

        createEquipment("装配线 1 号工位", assy, line3, dept2.getId(), "EQ-ASSY-0001",
                "ASM-01", "自建", LocalDate.of(2022, 1, 15), EquipmentStatus.RUNNING);
        createEquipment("装配线 2 号工位", assy, line3, dept2.getId(), "EQ-ASSY-0002",
                "ASM-02", "自建", LocalDate.of(2022, 1, 15), EquipmentStatus.RUNNING);
        createEquipment("气动压装机", assy, line3, dept2.getId(), "EQ-ASSY-0003",
                "QP-300", "亚德客", LocalDate.of(2023, 5, 9), EquipmentStatus.RUNNING);
        createEquipment("伺服拧紧机", assy, line3, dept2.getId(), "EQ-ASSY-0004",
                "ST-2000", "阿特拉斯", LocalDate.of(2023, 8, 21), EquipmentStatus.RUNNING);

        log.info("[dev-seed] 设备台账已初始化：1 厂区 / 2 车间 / 3 产线 / 3 分类 / 12 台设备");
    }

    /**
     * M2 演示排班：今天起 7 天都排 tech01 / tech02（幂等，已存在则跳过）。
     * 有排班才有自动派工，AC-06 的轮询示例可直接复现。
     */
    private void seedDutyPlan() {
        SysUser tech01 = userByUsername("tech01");
        SysUser tech02 = userByUsername("tech02");
        if (tech01 == null || tech02 == null) {
            return;
        }
        LocalDate today = LocalDate.now();
        int inserted = 0;
        for (int i = 0; i < 7; i++) {
            LocalDate date = today.plusDays(i);
            for (SysUser tech : List.of(tech01, tech02)) {
                Long exists = dutyMapper.selectCount(Wrappers.<SchDuty>lambdaQuery()
                        .eq(SchDuty::getDutyDate, date)
                        .eq(SchDuty::getTechnicianId, tech.getId()));
                if (exists != null && exists > 0) {
                    continue;
                }
                SchDuty duty = new SchDuty();
                duty.setDutyDate(date);
                duty.setTechnicianId(tech.getId());
                duty.setRemark("演示排班");
                duty.setCreatedBy(1L);
                dutyMapper.insert(duty);
                inserted++;
            }
        }
        log.info("[dev-seed] 值班排班已就绪：今天起 7 天 tech01/tech02，新增 {} 条", inserted);
    }

    private SysUser userByUsername(String username) {
        return userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username).last("LIMIT 1"));
    }

    private SysDepartment departmentByCode(String code) {
        return departmentMapper.selectOne(
                Wrappers.<SysDepartment>lambdaQuery().eq(SysDepartment::getCode, code).last("LIMIT 1"));
    }

    private Long ensureLocation(Long parentId, int level, String name, String code, int sortOrder) {
        EqLocation existing = locationMapper.selectOne(
                Wrappers.<EqLocation>lambdaQuery().eq(EqLocation::getCode, code).last("LIMIT 1"));
        if (existing != null) {
            return existing.getId();
        }
        EqLocation location = new EqLocation();
        location.setParentId(parentId);
        location.setLevel(level);
        location.setName(name);
        location.setCode(code);
        location.setSortOrder(sortOrder);
        locationMapper.insert(location);
        return location.getId();
    }

    private Long ensureCategory(String name, String code, int sortOrder) {
        EqCategory existing = categoryMapper.selectOne(
                Wrappers.<EqCategory>lambdaQuery().eq(EqCategory::getCode, code).last("LIMIT 1"));
        if (existing != null) {
            return existing.getId();
        }
        EqCategory category = new EqCategory();
        category.setParentId(0L);
        category.setName(name);
        category.setCode(code);
        category.setSortOrder(sortOrder);
        categoryMapper.insert(category);
        return category.getId();
    }

    private void createEquipment(String name, Long categoryId, Long locationId, Long deptId, String code,
                                 String model, String manufacturer, LocalDate purchaseDate, EquipmentStatus status) {
        EqEquipment equipment = new EqEquipment();
        equipment.setCode(code);
        equipment.setName(name);
        equipment.setCategoryId(categoryId);
        equipment.setLocationId(locationId);
        equipment.setDeptId(deptId);
        equipment.setModel(model);
        equipment.setManufacturer(manufacturer);
        equipment.setPurchaseDate(purchaseDate);
        equipment.setStatus(status.name());
        equipment.setManualMaintenance(0);
        equipment.setDeleted(0);
        equipmentMapper.insert(equipment);
    }
}
