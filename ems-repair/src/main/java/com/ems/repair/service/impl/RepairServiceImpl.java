package com.ems.repair.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ems.common.api.ErrorCode;
import com.ems.common.api.PageResult;
import com.ems.common.context.UserContext;
import com.ems.common.enums.EquipmentStatus;
import com.ems.common.enums.Priority;
import com.ems.common.enums.RequestStatus;
import com.ems.common.enums.WorkOrderAction;
import com.ems.common.enums.WorkOrderStatus;
import com.ems.common.exception.BizException;
import com.ems.common.no.NoGenerator;
import com.ems.common.security.LoginUser;
import com.ems.equipment.entity.EqEquipment;
import com.ems.equipment.mapper.EqEquipmentMapper;
import com.ems.equipment.service.EquipmentStatusService;
import com.ems.repair.dto.CancelDTO;
import com.ems.repair.dto.RepairQuery;
import com.ems.repair.dto.RepairSubmitDTO;
import com.ems.repair.entity.RpEquipmentLock;
import com.ems.repair.entity.RpRequest;
import com.ems.repair.entity.RpWorkOrder;
import com.ems.repair.entity.RpWorkOrderLog;
import com.ems.repair.mapper.RpEquipmentLockMapper;
import com.ems.repair.mapper.RpRequestMapper;
import com.ems.repair.mapper.RpWorkOrderLogMapper;
import com.ems.repair.mapper.RpWorkOrderMapper;
import com.ems.repair.service.DispatchService;
import com.ems.repair.service.RepairService;
import com.ems.repair.service.WorkOrderStateService;
import com.ems.repair.support.RepairSupport;
import com.ems.repair.vo.RepairRowVO;
import com.ems.repair.vo.RepairSubmitVO;
import com.ems.system.entity.SysDepartment;
import com.ems.system.entity.SysUser;
import com.ems.system.mapper.SysDepartmentMapper;
import com.ems.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 报修提交与查询实现（《04》第 1 节）。设备锁冲突是本类的核心一致性约束：
 * 预检查给友好 409，插入唯一键冲突做并发兜底，任何一步失败整事务回滚（报修单与工单都不落库）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RepairServiceImpl implements RepairService {

    private final RpRequestMapper requestMapper;
    private final RpWorkOrderMapper workOrderMapper;
    private final RpWorkOrderLogMapper logMapper;
    private final RpEquipmentLockMapper lockMapper;
    private final EqEquipmentMapper equipmentMapper;
    private final SysUserMapper userMapper;
    private final SysDepartmentMapper departmentMapper;
    private final EquipmentStatusService equipmentStatusService;
    private final DispatchService dispatchService;
    private final WorkOrderStateService workOrderStateService;

    private final NoGenerator noGenerator = new NoGenerator();

    @Override
    @Transactional
    public RepairSubmitVO submit(RepairSubmitDTO dto) {
        LoginUser user = UserContext.require();
        EqEquipment equipment = equipmentMapper.selectById(dto.getEquipmentId());
        if (equipment == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "设备不存在");
        }
        if (EquipmentStatus.STOPPED.name().equals(equipment.getStatus())
                || EquipmentStatus.SCRAPPED.name().equals(equipment.getStatus())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该设备已停用/报废，无法报修");
        }
        if (user.isOperator() && !equipment.getDeptId().equals(user.deptId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能为本车间设备报修");
        }

        RpEquipmentLock existingLock = lockMapper.selectById(equipment.getId());
        if (existingLock != null) {
            RpWorkOrder active = workOrderMapper.selectActiveByEquipment(equipment.getId());
            if (active != null) {
                throw conflict(active);
            }
            // 脏锁：工单已终态但锁残留，交由巡检清理；本次直接释放以便继续报修
            lockMapper.deleteById(equipment.getId());
            log.warn("[repair] 清理脏锁 equipment={} workOrder={}", equipment.getId(), existingLock.getWorkOrderId());
        }

        LocalDateTime now = LocalDateTime.now();
        boolean downtime = Boolean.TRUE.equals(dto.getIsDowntime());
        String priority = dto.getPriority() == null ? Priority.NORMAL.name() : dto.getPriority();
        validatePriority(priority);

        RpRequest request = new RpRequest();
        request.setEquipmentId(equipment.getId());
        request.setDeptId(equipment.getDeptId());
        request.setReporterId(user.userId());
        request.setFaultDesc(dto.getFaultDesc().trim());
        request.setPriority(priority);
        request.setIsDowntime(downtime ? 1 : 0);
        request.setDowntimeStart(downtime ? now : null);
        request.setPhotos(RepairSupport.toPhotosJson(dto.getPhotos()));
        request.setStatus(RequestStatus.SUBMITTED.name());
        request.setCreatedAt(now);
        noGenerator.generate("BX", now.toLocalDate(), requestMapper::selectMaxNo, no -> {
            request.setRequestNo(no);
            requestMapper.insert(request);
        });

        RpWorkOrder order = new RpWorkOrder();
        order.setOrderType("FAULT");
        order.setRequestId(request.getId());
        order.setEquipmentId(equipment.getId());
        order.setDeptId(equipment.getDeptId());
        order.setStatus(WorkOrderStatus.PENDING.name());
        order.setPriority(priority);
        order.setRejectCount(0);
        order.setShortageFlag(0);
        order.setVersion(0);
        order.setCreatedAt(now);
        noGenerator.generate("GD", now.toLocalDate(), workOrderMapper::selectMaxNo, no -> {
            order.setOrderNo(no);
            workOrderMapper.insert(order);
        });

        RpEquipmentLock lock = new RpEquipmentLock();
        lock.setEquipmentId(equipment.getId());
        lock.setWorkOrderId(order.getId());
        lock.setLockedBy(user.userId());
        lock.setLockedAt(now);
        try {
            lockMapper.insert(lock);
        } catch (DuplicateKeyException ex) {
            RpWorkOrder active = workOrderMapper.selectActiveByEquipment(equipment.getId());
            if (active != null) {
                throw conflict(active);
            }
            throw new BizException(ErrorCode.CONFLICT, "该设备已有报修在处理中，请刷新后重试");
        }

        if (downtime) {
            equipmentStatusService.recalc(equipment.getId());
        }
        writeLog(order.getId(), WorkOrderAction.CREATE, null, WorkOrderStatus.PENDING.name(),
                user.userId(), dto.getFaultDesc().trim());

        Long assigneeId = dispatchService.autoDispatch(order, now);
        String status = order.getStatus();
        return RepairSubmitVO.builder()
                .requestId(request.getId())
                .requestNo(request.getRequestNo())
                .workOrderId(order.getId())
                .orderNo(order.getOrderNo())
                .status(status)
                .statusLabel(RepairSupport.statusLabel(status))
                .assigneeName(assigneeId == null ? null : userName(assigneeId))
                .build();
    }

    @Override
    public PageResult<RepairRowVO> page(RepairQuery query) {
        LoginUser user = UserContext.require();
        var wrapper = Wrappers.<RpRequest>lambdaQuery();
        applyScope(wrapper, user);
        applyFilters(wrapper, query);
        return doPage(query, wrapper);
    }

    @Override
    public PageResult<RepairRowVO> my(RepairQuery query) {
        LoginUser user = UserContext.require();
        var wrapper = Wrappers.<RpRequest>lambdaQuery().eq(RpRequest::getReporterId, user.userId());
        applyFilters(wrapper, query);
        return doPage(query, wrapper);
    }

    @Override
    public RepairRowVO detail(Long id) {
        RpRequest request = requireRequest(id);
        LoginUser user = UserContext.require();
        if (!user.hasGlobalDataScope() && !request.getDeptId().equals(user.deptId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权查看其他车间的报修单");
        }
        return assemble(List.of(request)).get(0);
    }

    @Override
    @Transactional
    public void cancel(Long id, CancelDTO dto) {
        RpRequest request = requireRequest(id);
        LoginUser user = UserContext.require();
        boolean reporterMe = user.userId().equals(request.getReporterId());
        if (!reporterMe && !user.isEquipManager()) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能撤销本人提交的报修");
        }
        if (RequestStatus.CANCELLED.name().equals(request.getStatus())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该报修单已撤销");
        }
        RpWorkOrder order = workOrderMapper.selectOne(Wrappers.<RpWorkOrder>lambdaQuery()
                .eq(RpWorkOrder::getRequestId, id)
                .orderByDesc(RpWorkOrder::getId)
                .last("LIMIT 1"));
        if (order == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该报修单没有对应工单");
        }
        CancelDTO payload = new CancelDTO();
        payload.setReason(dto != null && dto.getReason() != null && !dto.getReason().isBlank()
                ? dto.getReason()
                : "报修人撤销");
        payload.setEquipmentRestored(dto == null ? null : dto.getEquipmentRestored());
        workOrderStateService.cancel(order.getId(), payload);
        log.info("[repair] 报修单 {} 已撤销（工单 {}）", request.getRequestNo(), order.getOrderNo());
    }

    // ------------------------------------------------------------------ 内部

    private void applyScope(com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<RpRequest> wrapper,
                            LoginUser user) {
        if (user.hasGlobalDataScope()) {
            return;
        }
        if (user.deptId() == null) {
            wrapper.eq(RpRequest::getDeptId, -1L);
            return;
        }
        wrapper.eq(RpRequest::getDeptId, user.deptId());
    }

    private void applyFilters(com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<RpRequest> wrapper,
                              RepairQuery query) {
        if (query.getStatus() != null && !query.getStatus().isBlank()) {
            wrapper.eq(RpRequest::getStatus, query.getStatus());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(RpRequest::getDeptId, query.getDeptId());
        }
        if (query.getEquipmentId() != null) {
            wrapper.eq(RpRequest::getEquipmentId, query.getEquipmentId());
        }
        if (query.getStartDate() != null) {
            wrapper.ge(RpRequest::getCreatedAt, query.getStartDate().atStartOfDay());
        }
        if (query.getEndDate() != null) {
            wrapper.lt(RpRequest::getCreatedAt, query.getEndDate().plusDays(1).atStartOfDay());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String keyword = query.getKeyword().trim();
            List<Long> equipmentIds = equipmentMapper.selectList(Wrappers.<EqEquipment>lambdaQuery()
                            .and(w -> w.like(EqEquipment::getName, keyword).or().like(EqEquipment::getCode, keyword)))
                    .stream().map(EqEquipment::getId).toList();
            if (equipmentIds.isEmpty()) {
                wrapper.like(RpRequest::getRequestNo, keyword);
            } else {
                wrapper.and(w -> w.like(RpRequest::getRequestNo, keyword)
                        .or().in(RpRequest::getEquipmentId, equipmentIds));
            }
        }
        wrapper.orderByDesc(RpRequest::getId);
    }

    private PageResult<RepairRowVO> doPage(RepairQuery query,
                                           com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<RpRequest> wrapper) {
        Page<RpRequest> page = requestMapper.selectPage(
                new Page<>(query.normalizedPageNum(), query.normalizedPageSize()), wrapper);
        return PageResult.of(assemble(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    private List<RepairRowVO> assemble(List<RpRequest> requests) {
        if (requests.isEmpty()) {
            return List.of();
        }
        Map<Long, EqEquipment> equipments = equipmentMapper.selectBatchIds(
                        requests.stream().map(RpRequest::getEquipmentId).distinct().toList())
                .stream().collect(Collectors.toMap(EqEquipment::getId, Function.identity(), (a, b) -> a));
        Map<Long, SysUser> users = userMapper.selectBatchIds(
                        requests.stream().map(RpRequest::getReporterId).distinct().toList())
                .stream().collect(Collectors.toMap(SysUser::getId, Function.identity(), (a, b) -> a));
        Map<Long, SysDepartment> departments = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(SysDepartment::getId, Function.identity(), (a, b) -> a));
        Map<Long, RpWorkOrder> orders = workOrderMapper.selectList(Wrappers.<RpWorkOrder>lambdaQuery()
                        .in(RpWorkOrder::getRequestId, requests.stream().map(RpRequest::getId).toList()))
                .stream().collect(Collectors.toMap(RpWorkOrder::getRequestId, Function.identity(), (a, b) -> a));
        LoginUser me = UserContext.get();

        return requests.stream().map(request -> {
            EqEquipment equipment = equipments.get(request.getEquipmentId());
            SysUser reporter = users.get(request.getReporterId());
            SysDepartment department = departments.get(request.getDeptId());
            RpWorkOrder order = orders.get(request.getId());
            boolean canCancel = order != null
                    && (WorkOrderStatus.PENDING.name().equals(order.getStatus())
                    || WorkOrderStatus.ASSIGNED.name().equals(order.getStatus()))
                    && (me != null && (me.userId().equals(request.getReporterId()) || me.isEquipManager()));
            return RepairRowVO.builder()
                    .id(request.getId())
                    .requestNo(request.getRequestNo())
                    .equipmentId(request.getEquipmentId())
                    .equipmentCode(equipment == null ? null : equipment.getCode())
                    .equipmentName(equipment == null ? null : equipment.getName())
                    .deptId(request.getDeptId())
                    .deptName(department == null ? null : department.getName())
                    .reporterId(request.getReporterId())
                    .reporterName(reporter == null ? null : reporter.getRealName())
                    .faultDesc(request.getFaultDesc())
                    .priority(request.getPriority())
                    .priorityLabel(RepairSupport.priorityLabel(request.getPriority()))
                    .isDowntime(request.downtimeOn())
                    .status(request.getStatus())
                    .statusLabel(RepairSupport.requestStatusLabel(request.getStatus()))
                    .createdAt(request.getCreatedAt())
                    .workOrderId(order == null ? null : order.getId())
                    .orderNo(order == null ? null : order.getOrderNo())
                    .orderStatus(order == null ? null : order.getStatus())
                    .orderStatusLabel(order == null ? null : RepairSupport.statusLabel(order.getStatus()))
                    .canCancel(canCancel)
                    .photos(RepairSupport.parsePhotos(request.getPhotos()))
                    .build();
        }).toList();
    }

    private BizException conflict(RpWorkOrder active) {
        String reporterName = null;
        RpRequest request = active.getRequestId() == null ? null : requestMapper.selectById(active.getRequestId());
        if (request != null) {
            reporterName = userName(request.getReporterId());
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("conflictType", "EQUIPMENT_OCCUPIED");
        data.put("activeOrderId", active.getId());
        data.put("orderNo", active.getOrderNo());
        data.put("status", active.getStatus());
        data.put("statusLabel", RepairSupport.statusLabel(active.getStatus()));
        data.put("reporterName", reporterName);
        return new BizException(ErrorCode.CONFLICT,
                "该设备已有报修在处理中，您可以提交补充报修", data);
    }

    private RpRequest requireRequest(Long id) {
        RpRequest request = requestMapper.selectById(id);
        if (request == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "报修单不存在");
        }
        return request;
    }

    private String userName(Long userId) {
        SysUser user = userMapper.selectById(userId);
        return user == null ? null : user.getRealName();
    }

    private void validatePriority(String priority) {
        for (Priority value : Priority.values()) {
            if (value.name().equals(priority)) {
                return;
            }
        }
        throw new BizException(ErrorCode.BAD_REQUEST, "优先级非法：" + priority);
    }

    private void writeLog(Long orderId, WorkOrderAction action, String from, String to, Long operatorId, String remark) {
        RpWorkOrderLog logRow = new RpWorkOrderLog();
        logRow.setWorkOrderId(orderId);
        logRow.setAction(action.name());
        logRow.setFromStatus(from);
        logRow.setToStatus(to);
        logRow.setOperatorId(operatorId);
        logRow.setRemark(remark);
        logMapper.insert(logRow);
    }
}
