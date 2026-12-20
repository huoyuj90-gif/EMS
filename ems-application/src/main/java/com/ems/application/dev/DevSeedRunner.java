package com.ems.application.dev;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ems.common.enums.EquipmentStatus;
import com.ems.common.enums.Priority;
import com.ems.common.enums.RequestStatus;
import com.ems.common.enums.StockChangeType;
import com.ems.common.enums.WorkOrderAction;
import com.ems.common.enums.WorkOrderStatus;
import com.ems.equipment.entity.EqCategory;
import com.ems.equipment.entity.EqEquipment;
import com.ems.equipment.entity.EqLocation;
import com.ems.equipment.mapper.EqCategoryMapper;
import com.ems.equipment.mapper.EqEquipmentMapper;
import com.ems.equipment.mapper.EqLocationMapper;
import com.ems.repair.entity.RpEquipmentLock;
import com.ems.repair.entity.RpRequest;
import com.ems.repair.entity.RpWorkOrder;
import com.ems.repair.entity.RpWorkOrderLog;
import com.ems.repair.mapper.RpEquipmentLockMapper;
import com.ems.repair.mapper.RpRequestMapper;
import com.ems.repair.mapper.RpWorkOrderLogMapper;
import com.ems.repair.mapper.RpWorkOrderMapper;
import com.ems.schedule.entity.SchDuty;
import com.ems.schedule.mapper.SchDutyMapper;
import com.ems.spare.entity.SpPart;
import com.ems.spare.entity.SpStockLog;
import com.ems.spare.entity.SpUsage;
import com.ems.spare.mapper.SpPartMapper;
import com.ems.spare.mapper.SpStockLogMapper;
import com.ems.spare.mapper.SpUsageMapper;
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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 开发期种子数据（幂等，仅在 dev + 数据库模式生效）：
 * <ol>
 *   <li>3 个车间 / 维修班组 + 7 个演示账号（密码 123456）；</li>
 *   <li>1 个厂区、3 条产线、3 个分类、12 台设备（M1 台账可直接演示）；</li>
 *   <li>备件台账 8 条 + 历史工单 33 张（覆盖 6 种状态）+ 设备锁 + 领用流水（M4 的 T56）。</li>
 * </ol>
 * 历史数据按「当天往前推」动态生成，重跑时若工单已 ≥30 条则整体跳过；M1~M3 冒烟脚本会先清空业务表，
 * 因此脚本回归期间不会被种子数据干扰，重启后端后再次自动补齐。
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
    private final SpPartMapper partMapper;
    private final SpUsageMapper usageMapper;
    private final SpStockLogMapper stockLogMapper;
    private final RpRequestMapper requestMapper;
    private final RpWorkOrderMapper workOrderMapper;
    private final RpWorkOrderLogMapper workOrderLogMapper;
    private final RpEquipmentLockMapper equipmentLockMapper;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter DAY_SHORT = DateTimeFormatter.ofPattern("yyMMdd");

    @Override
    public void run(ApplicationArguments args) {
        try {
            seedUsers();
            seedEquipmentMaster();
            seedDicts();
            seedDutyPlan();
            seedSpareParts();
            seedHistoryOrders();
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

    // --------------------------------------------------------------- 备件台账

    private record PartSeed(String no, String name, String spec, String unit, String price, int stock, int safety) {
    }

    private void seedSpareParts() {
        Long existing = partMapper.selectCount(null);
        if (existing != null && existing > 0) {
            log.info("[dev-seed] sp_part 已有数据，跳过备件初始化");
            return;
        }
        List<PartSeed> seeds = List.of(
                new PartSeed("PJ-0001", "主轴轴承", "6208-2RS", "个", "128.00", 20, 5),
                new PartSeed("PJ-0002", "三角传动带", "B-1400", "根", "46.50", 30, 8),
                new PartSeed("PJ-0003", "硬质合金刀片", "CNMG120408", "片", "38.00", 120, 30),
                new PartSeed("PJ-0004", "中间继电器", "MY2NJ DC24V", "个", "22.80", 40, 10),
                new PartSeed("PJ-0005", "气缸密封圈", "SC63 全套", "套", "65.00", 15, 4),
                new PartSeed("PJ-0006", "导轨润滑油", "L-HG68", "升", "18.50", 200, 50),
                new PartSeed("PJ-0007", "接近开关", "LJ12A3-4-Z/BX", "个", "35.00", 25, 6),
                new PartSeed("PJ-0008", "伺服驱动器", "SV600-2.2kW", "台", "2600.00", 3, 5));
        for (PartSeed seed : seeds) {
            SpPart part = new SpPart();
            part.setPartNo(seed.no());
            part.setName(seed.name());
            part.setSpec(seed.spec());
            part.setUnit(seed.unit());
            part.setPrice(new BigDecimal(seed.price()));
            part.setStockQty(seed.stock());
            part.setSafetyStock(seed.safety());
            part.setDeleted(0);
            partMapper.insert(part);
        }
        log.info("[dev-seed] 备件台账已初始化：{} 条（含低于安全库存的伺服驱动器，便于演示缺件提醒）", seeds.size());
    }

    // --------------------------------------------------------------- 历史工单

    /** 一张历史工单的生成参数；时间戳由状态推导，保证 accepted/completed/closed 的先后关系自洽。 */
    private record OrderSpec(EqEquipment equipment, SysUser technician, SysUser reporter, WorkOrderStatus status,
                             int daysAgo, int hour, boolean downtime, int workMinutes,
                             boolean rejected, boolean shortage) {
    }

    private void seedHistoryOrders() {
        Long existing = workOrderMapper.selectCount(null);
        if (existing != null && existing > 0) {
            log.info("[dev-seed] rp_work_order 已有 {} 条，跳过历史工单初始化（避免与其它测试数据重复）", existing);
            return;
        }
        List<EqEquipment> equipments = equipmentMapper.selectList(Wrappers.<EqEquipment>lambdaQuery()
                .eq(EqEquipment::getDeleted, 0).orderByAsc(EqEquipment::getId));
        List<SpPart> parts = partMapper.selectList(Wrappers.<SpPart>lambdaQuery()
                .eq(SpPart::getDeleted, 0).orderByAsc(SpPart::getId));
        SysUser tech01 = userByUsername("tech01");
        SysUser tech02 = userByUsername("tech02");
        SysUser op01 = userByUsername("op01");
        SysUser op02 = userByUsername("op02");
        SysUser equip = userByUsername("equip");
        if (equipments.size() < 12 || tech01 == null || tech02 == null || op01 == null || op02 == null) {
            log.warn("[dev-seed] 设备或账号不足 12 台/7 个，跳过历史工单初始化");
            return;
        }

        Map<Long, Integer> stockLeft = new LinkedHashMap<>();
        parts.forEach(part -> stockLeft.put(part.getId(), part.getStockQty()));

        List<OrderSpec> specs = new ArrayList<>();
        // 24 张已关闭故障工单（覆盖停机/不停机、驳回、缺件）
        for (int i = 0; i < 24; i++) {
            specs.add(new OrderSpec(equipments.get(i % 8), i % 2 == 0 ? tech01 : tech02, i % 2 == 0 ? op01 : op02,
                    WorkOrderStatus.CLOSED, 3 + i * 2, 8 + (i % 8), i % 3 != 0,
                    45 + (i * 17) % 150, i % 7 == 0, i % 9 == 0));
        }
        // 4 张已取消（报修后生产自行恢复）
        for (int i = 0; i < 4; i++) {
            specs.add(new OrderSpec(equipments.get(i), i % 2 == 0 ? tech01 : tech02, i % 2 == 0 ? op01 : op02,
                    WorkOrderStatus.CANCELLED, 40 + i * 5, 10 + i, true, 0, false, false));
        }
        // 5 张活动工单（4 种非终态 + 设备锁，供设备锁巡检与看板演示）
        specs.add(new OrderSpec(equipments.get(8), tech01, op01, WorkOrderStatus.WAITING_CONFIRM, 1, 9, true, 90, false, false));
        specs.add(new OrderSpec(equipments.get(9), tech02, op02, WorkOrderStatus.IN_PROGRESS, 1, 13, true, 120, false, false));
        specs.add(new OrderSpec(equipments.get(10), tech01, op01, WorkOrderStatus.ASSIGNED, 0, 8, false, 60, false, false));
        specs.add(new OrderSpec(equipments.get(11), tech02, op02, WorkOrderStatus.PENDING, 0, 10, true, 60, false, false));
        specs.add(new OrderSpec(equipments.get(7), tech01, op01, WorkOrderStatus.WAITING_CONFIRM, 2, 15, false, 75, false, false));

        int seq = 900;
        for (OrderSpec spec : specs) {
            createHistoryOrder(seq++, spec, parts, stockLeft, equip);
        }
        applyStockLeft(parts, stockLeft);
        log.info("[dev-seed] 历史工单已初始化：{} 张（已关闭 24 / 已取消 4 / 活动 5），覆盖 6 种状态并含设备锁与领用流水",
                specs.size());
    }

    private void createHistoryOrder(int seq, OrderSpec spec, List<SpPart> parts, Map<Long, Integer> stockLeft,
                                    SysUser operator) {
        LocalDate day = LocalDate.now().minusDays(spec.daysAgo());
        LocalDateTime created = day.atTime(spec.hour(), (seq * 7) % 60);
        LocalDateTime assigned = created.plusMinutes(5);
        LocalDateTime accepted = assigned.plusMinutes(15);
        LocalDateTime completed = accepted.plusMinutes(spec.workMinutes());
        LocalDateTime confirmed = completed.plusMinutes(45);
        LocalDateTime closed = confirmed.plusMinutes(20);
        boolean isClosed = spec.status() == WorkOrderStatus.CLOSED;
        boolean isCancelled = spec.status() == WorkOrderStatus.CANCELLED;

        RpRequest request = new RpRequest();
        request.setRequestNo("REQ" + day.format(DAY) + String.format("%04d", seq));
        request.setEquipmentId(spec.equipment().getId());
        request.setDeptId(spec.equipment().getDeptId());
        request.setReporterId(spec.reporter().getId());
        request.setFaultDesc("生产过程中设备" + (spec.downtime() ? "异响并停机" : "出现轻微异常") + "，需检修确认");
        request.setPriority(spec.rejected() ? Priority.URGENT.name() : Priority.NORMAL.name());
        request.setIsDowntime(spec.downtime() ? 1 : 0);
        request.setDowntimeStart(spec.downtime() ? created : null);
        request.setStatus(isCancelled ? RequestStatus.CANCELLED.name() : RequestStatus.SUBMITTED.name());
        if (isCancelled) {
            request.setCancelReason("生产自行恢复，撤销报修");
            request.setCancelledAt(created.plusMinutes(40));
        }
        request.setCreatedAt(created);
        request.setUpdatedAt(created);
        requestMapper.insert(request);

        RpWorkOrder order = new RpWorkOrder();
        order.setOrderNo("WO" + day.format(DAY_SHORT) + String.format("%04d", seq));
        order.setOrderType("FAULT");
        order.setRequestId(request.getId());
        order.setEquipmentId(spec.equipment().getId());
        order.setDeptId(spec.equipment().getDeptId());
        order.setAssigneeId(spec.status() == WorkOrderStatus.PENDING ? null : spec.technician().getId());
        order.setStatus(spec.status().name());
        order.setPriority(request.getPriority());
        order.setRejectCount(spec.rejected() ? 1 : 0);
        order.setShortageFlag(isClosed && spec.shortage() ? 1 : 0);
        order.setVersion(0);
        order.setCreatedAt(created);
        order.setUpdatedAt(created);
        if (!isCancelled && spec.status() != WorkOrderStatus.PENDING) {
            order.setAssignedAt(assigned);
            order.setAcceptedAt(spec.status() == WorkOrderStatus.ASSIGNED ? null : accepted);
        }
        if (isClosed || spec.status() == WorkOrderStatus.WAITING_CONFIRM) {
            order.setCompletedAt(completed);
            order.setRecoveryTime(completed);
            order.setWorkHours(BigDecimal.valueOf(spec.workMinutes())
                    .divide(BigDecimal.valueOf(60), 1, RoundingMode.HALF_UP));
            order.setFaultCause("长期磨损导致配合间隙超差");
            order.setRepairAction("更换易损件、清理并复测精度");
            order.setEquipmentRestored(1);
            order.setDowntimeMinutes(spec.downtime() ? spec.workMinutes() + 30 : 0);
        }
        if (isClosed) {
            order.setConfirmedAt(confirmed);
            order.setClosedAt(closed);
        }
        if (isCancelled) {
            order.setCancelledAt(created.plusMinutes(40));
            order.setCancelReason("生产自行恢复，撤销报修");
        }
        workOrderMapper.insert(order);

        writeLog(order.getId(), WorkOrderAction.CREATE, null, WorkOrderStatus.PENDING, request.getReporterId(),
                "提交报修", created);
        if (order.getAssigneeId() != null) {
            writeLog(order.getId(), WorkOrderAction.ASSIGN, WorkOrderStatus.PENDING, WorkOrderStatus.ASSIGNED,
                    operator.getId(), "自动派工", assigned);
        }
        if (order.getAcceptedAt() != null) {
            writeLog(order.getId(), WorkOrderAction.ACCEPT, WorkOrderStatus.ASSIGNED, WorkOrderStatus.IN_PROGRESS,
                    order.getAssigneeId(), "接单", accepted);
        }
        if (order.getCompletedAt() != null) {
            writeLog(order.getId(), WorkOrderAction.COMPLETE, WorkOrderStatus.IN_PROGRESS,
                    WorkOrderStatus.WAITING_CONFIRM, order.getAssigneeId(), "报完成", completed);
        }
        if (isClosed) {
            writeLog(order.getId(), WorkOrderAction.CONFIRM, WorkOrderStatus.WAITING_CONFIRM,
                    WorkOrderStatus.CLOSED, operator.getId(), "确认关闭", closed);
        }
        if (isCancelled) {
            writeLog(order.getId(), WorkOrderAction.CANCEL, WorkOrderStatus.PENDING, WorkOrderStatus.CANCELLED,
                    request.getReporterId(), "生产自行恢复", order.getCancelledAt());
        }
        if (Integer.valueOf(1).equals(order.getShortageFlag())) {
            // 缺件日志落在「昨天」，让每日 09:00 的缺件汇总任务有可演示的数据
            LocalDateTime shortageAt = LocalDate.now().minusDays(1).atTime(14, 20);
            writeLog(order.getId(), WorkOrderAction.SHORTAGE, WorkOrderStatus.IN_PROGRESS,
                    WorkOrderStatus.IN_PROGRESS, order.getAssigneeId(), "缺主轴轴承，等待到货", shortageAt);
        }

        boolean active = spec.status() == WorkOrderStatus.PENDING || spec.status() == WorkOrderStatus.ASSIGNED
                || spec.status() == WorkOrderStatus.IN_PROGRESS || spec.status() == WorkOrderStatus.WAITING_CONFIRM;
        if (active) {
            Long locked = equipmentLockMapper.selectCount(Wrappers.<RpEquipmentLock>lambdaQuery()
                    .eq(RpEquipmentLock::getEquipmentId, spec.equipment().getId()));
            if (locked != null && locked > 0) {
                log.warn("[dev-seed] 设备 {} 已被其它工单占用，跳过加锁", spec.equipment().getCode());
            } else {
                RpEquipmentLock lock = new RpEquipmentLock();
                lock.setEquipmentId(spec.equipment().getId());
                lock.setWorkOrderId(order.getId());
                lock.setLockedAt(created);
                lock.setLockedBy(request.getReporterId());
                equipmentLockMapper.insert(lock);
                if (spec.downtime()) {
                    equipmentMapper.update(null, Wrappers.<EqEquipment>lambdaUpdate()
                            .eq(EqEquipment::getId, spec.equipment().getId())
                            .set(EqEquipment::getStatus, EquipmentStatus.MAINTENANCE.name()));
                }
            }
        }

        if (isClosed && !parts.isEmpty() && seq % 3 == 0) {
            SpPart part = parts.get(seq % parts.size());
            int qty = 1 + seq % 2;
            int before = stockLeft.getOrDefault(part.getId(), part.getStockQty());
            if (before >= qty) {
                SpUsage usage = new SpUsage();
                usage.setWorkOrderId(order.getId());
                usage.setPartId(part.getId());
                usage.setQuantity(qty);
                usage.setUnitPrice(part.getPrice());
                usage.setAmount(part.getPrice().multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP));
                usage.setUsedBy(order.getAssigneeId());
                usage.setUsedAt(completed);
                usage.setCreatedAt(completed);
                usageMapper.insert(usage);

                SpStockLog stockLog = new SpStockLog();
                stockLog.setPartId(part.getId());
                stockLog.setChangeType(StockChangeType.OUT.name());
                stockLog.setQuantity(qty);
                stockLog.setBeforeQty(before);
                stockLog.setAfterQty(before - qty);
                stockLog.setRefId(order.getId());
                stockLog.setOperatorId(order.getAssigneeId());
                stockLog.setRemark("工单 " + order.getOrderNo() + " 领用");
                stockLog.setCreatedAt(completed);
                stockLogMapper.insert(stockLog);
                stockLeft.put(part.getId(), before - qty);
            }
        }
    }

    private void applyStockLeft(List<SpPart> parts, Map<Long, Integer> stockLeft) {
        int changed = 0;
        for (SpPart part : parts) {
            Integer left = stockLeft.get(part.getId());
            if (left != null && !left.equals(part.getStockQty())) {
                partMapper.update(null, Wrappers.<SpPart>lambdaUpdate()
                        .eq(SpPart::getId, part.getId())
                        .set(SpPart::getStockQty, left));
                changed++;
            }
        }
        if (changed > 0) {
            log.info("[dev-seed] 备件库存已按历史领用扣减：{} 个备件", changed);
        }
    }

    private void writeLog(Long orderId, WorkOrderAction action, WorkOrderStatus from, WorkOrderStatus to,
                          Long operatorId, String remark, LocalDateTime at) {
        RpWorkOrderLog logRow = new RpWorkOrderLog();
        logRow.setWorkOrderId(orderId);
        logRow.setAction(action.name());
        logRow.setFromStatus(from == null ? null : from.name());
        logRow.setToStatus(to == null ? null : to.name());
        logRow.setOperatorId(operatorId == null ? 1L : operatorId);
        logRow.setRemark(remark);
        logRow.setCreatedAt(at);
        workOrderLogMapper.insert(logRow);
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
