package com.ems.repair.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ems.common.api.ErrorCode;
import com.ems.common.api.PageResult;
import com.ems.common.context.UserContext;
import com.ems.common.enums.WorkOrderAction;
import com.ems.common.enums.WorkOrderStatus;
import com.ems.common.exception.BizException;
import com.ems.common.security.LoginUser;
import com.ems.equipment.entity.EqEquipment;
import com.ems.equipment.mapper.EqEquipmentMapper;
import com.ems.equipment.service.EquipmentService;
import com.ems.equipment.vo.EquipmentVO;
import com.ems.repair.dto.WorkOrderQuery;
import com.ems.repair.entity.RpRequest;
import com.ems.repair.entity.RpSupplement;
import com.ems.repair.entity.RpWorkOrder;
import com.ems.repair.entity.RpWorkOrderLog;
import com.ems.repair.mapper.RpRequestMapper;
import com.ems.repair.mapper.RpSupplementMapper;
import com.ems.repair.mapper.RpWorkOrderLogMapper;
import com.ems.repair.mapper.RpWorkOrderMapper;
import com.ems.repair.service.WorkOrderService;
import com.ems.repair.support.RepairSupport;
import com.ems.spare.service.SpareUsageService;
import com.ems.repair.vo.WorkOrderActionVO;
import com.ems.repair.vo.WorkOrderDetailVO;
import com.ems.repair.vo.WorkOrderRowVO;
import com.ems.system.entity.SysDepartment;
import com.ems.system.entity.SysUser;
import com.ems.system.mapper.SysDepartmentMapper;
import com.ems.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 工单查询实现。超时排序下推到 SQL（保证分页正确），overdue 字段再在 Java 侧按同一口径计算。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkOrderServiceImpl implements WorkOrderService {

    private static final String OVERDUE_SQL =
            "(priority = 'URGENT' AND status = 'ASSIGNED' AND assigned_at IS NOT NULL "
                    + "AND assigned_at < DATE_SUB(NOW(), INTERVAL 2 HOUR))";

    private final RpWorkOrderMapper workOrderMapper;
    private final RpRequestMapper requestMapper;
    private final RpSupplementMapper supplementMapper;
    private final RpWorkOrderLogMapper logMapper;
    private final EqEquipmentMapper equipmentMapper;
    private final SysUserMapper userMapper;
    private final SysDepartmentMapper departmentMapper;
    private final EquipmentService equipmentService;
    private final SpareUsageService usageService;

    @Override
    public PageResult<WorkOrderRowVO> page(WorkOrderQuery query) {
        LoginUser user = UserContext.require();
        LambdaQueryWrapper<RpWorkOrder> wrapper = Wrappers.lambdaQuery();
        applyScope(wrapper, user, false);
        applyFilters(wrapper, query);
        applySort(wrapper, query);
        return doPage(query, wrapper);
    }

    @Override
    public PageResult<WorkOrderRowVO> my(WorkOrderQuery query) {
        LoginUser user = UserContext.require();
        LambdaQueryWrapper<RpWorkOrder> wrapper = Wrappers.<RpWorkOrder>lambdaQuery()
                .eq(RpWorkOrder::getAssigneeId, user.userId());
        applyFilters(wrapper, query);
        applySort(wrapper, query);
        return doPage(query, wrapper);
    }

    @Override
    public WorkOrderDetailVO detail(Long id) {
        RpWorkOrder order = requireOrder(id);
        LoginUser user = UserContext.require();
        ensureVisible(order, user);

        RpRequest request = order.getRequestId() == null ? null : requestMapper.selectById(order.getRequestId());
        EqEquipment equipment = equipmentMapper.selectById(order.getEquipmentId());
        EquipmentVO equipmentVo = safeEquipmentDetail(order.getEquipmentId());
        SysUser assignee = order.getAssigneeId() == null ? null : userMapper.selectById(order.getAssigneeId());
        SysDepartment department = departmentMapper.selectById(order.getDeptId());
        SysUser reporter = request == null ? null : userMapper.selectById(request.getReporterId());

        List<RpSupplement> supplements = supplementMapper.selectList(Wrappers.<RpSupplement>lambdaQuery()
                .eq(RpSupplement::getWorkOrderId, order.getId())
                .orderByAsc(RpSupplement::getId));
        Map<Long, SysUser> supplementUsers = loadUsers(supplements.stream()
                .flatMap(s -> java.util.stream.Stream.of(s.getApplicantId(), s.getApprovedBy()))
                .filter(java.util.Objects::nonNull)
                .distinct().toList());

        List<RpWorkOrderLog> logs = logMapper.selectList(Wrappers.<RpWorkOrderLog>lambdaQuery()
                .eq(RpWorkOrderLog::getWorkOrderId, order.getId())
                .orderByAsc(RpWorkOrderLog::getId));
        Map<Long, SysUser> logUsers = loadUsers(logs.stream().map(RpWorkOrderLog::getOperatorId)
                .filter(operatorId -> operatorId != null && operatorId > 0).distinct().toList());

        return WorkOrderDetailVO.builder()
                .id(order.getId())
                .orderNo(order.getOrderNo())
                .orderType(order.getOrderType())
                .status(order.getStatus())
                .statusLabel(RepairSupport.statusLabel(order.getStatus()))
                .priority(order.getPriority())
                .priorityLabel(RepairSupport.priorityLabel(order.getPriority()))
                .assigneeId(order.getAssigneeId())
                .assigneeName(assignee == null ? null : assignee.getRealName())
                .deptId(order.getDeptId())
                .deptName(department == null ? null : department.getName())
                .version(order.getVersion())
                .overdue(RepairSupport.overdue(order, LocalDateTime.now()))
                .shortage(order.shortageOn())
                .assignedAt(order.getAssignedAt())
                .acceptedAt(order.getAcceptedAt())
                .completedAt(order.getCompletedAt())
                .confirmedAt(order.getConfirmedAt())
                .closedAt(order.getClosedAt())
                .cancelledAt(order.getCancelledAt())
                .createdAt(order.getCreatedAt())
                .faultCause(order.getFaultCause())
                .repairAction(order.getRepairAction())
                .workHours(order.getWorkHours())
                .recoveryTime(order.getRecoveryTime())
                .downtimeMinutes(order.getDowntimeMinutes())
                .rejectCount(order.getRejectCount())
                .rejectReason(order.getRejectReason())
                .cancelReason(order.getCancelReason())
                .equipmentRestored(order.getEquipmentRestored() == null ? null : order.getEquipmentRestored() == 1)
                .equipment(WorkOrderDetailVO.EquipmentBrief.builder()
                        .id(order.getEquipmentId())
                        .code(equipment == null ? null : equipment.getCode())
                        .name(equipment == null ? null : equipment.getName())
                        .deptName(department == null ? null : department.getName())
                        .status(equipment == null ? null : equipment.getStatus())
                        .statusLabel(equipment == null ? null : RepairSupport.equipmentStatusLabel(equipment.getStatus()))
                        .locationPath(equipmentVo == null ? null : equipmentVo.getLocationPath())
                        .build())
                .request(request == null ? null : WorkOrderDetailVO.RequestBrief.builder()
                        .id(request.getId())
                        .requestNo(request.getRequestNo())
                        .reporterId(request.getReporterId())
                        .reporterName(reporter == null ? null : reporter.getRealName())
                        .faultDesc(request.getFaultDesc())
                        .priority(request.getPriority())
                        .isDowntime(request.downtimeOn())
                        .downtimeStart(request.getDowntimeStart())
                        .photos(RepairSupport.parsePhotos(request.getPhotos()))
                        .createdAt(request.getCreatedAt())
                        .build())
                .supplements(supplements.stream().map(s -> WorkOrderDetailVO.SupplementRow.builder()
                        .id(s.getId())
                        .supplementNo(s.getSupplementNo())
                        .applicantId(s.getApplicantId())
                        .applicantName(nameOf(supplementUsers, s.getApplicantId()))
                        .supplementDesc(s.getSupplementDesc())
                        .status(s.getStatus())
                        .statusLabel(RepairSupport.supplementStatusLabel(s.getStatus()))
                        .isProxy(s.getIsProxy() != null && s.getIsProxy() == 1)
                        .approvedByName(nameOf(supplementUsers, s.getApprovedBy()))
                        .rejectReason(s.getRejectReason())
                        .createdAt(s.getCreatedAt())
                        .photos(RepairSupport.parsePhotos(s.getPhotos()))
                        .build()).toList())
                .usages(usageService.listByWorkOrder(order.getId()).stream()
                        .map(usage -> WorkOrderDetailVO.UsageRow.builder()
                                .id(usage.getId())
                                .partId(usage.getPartId())
                                .partNo(usage.getPartNo())
                                .partName(usage.getPartName())
                                .spec(usage.getSpec())
                                .unit(usage.getUnit())
                                .quantity(usage.getQuantity())
                                .unitPrice(usage.getUnitPrice())
                                .amount(usage.getAmount())
                                .usedByName(usage.getUsedByName())
                                .usedAt(usage.getUsedAt())
                                .build()).toList())
                .logs(logs.stream().map(row -> WorkOrderDetailVO.LogRow.builder()
                        .id(row.getId())
                        .action(row.getAction())
                        .actionLabel(RepairSupport.actionLabel(row.getAction()))
                        .fromStatus(row.getFromStatus())
                        .toStatus(row.getToStatus())
                        .operatorId(row.getOperatorId())
                        .operatorName(row.getOperatorId() != null && row.getOperatorId() == 0
                                ? "系统" : nameOf(logUsers, row.getOperatorId()))
                        .remark(row.getRemark())
                        .createdAt(row.getCreatedAt())
                        .build()).toList())
                .allowedActions(allowedActions(order, request, user))
                .build();
    }

    @Override
    public WorkOrderActionVO toActionVO(RpWorkOrder order) {
        SysUser assignee = order.getAssigneeId() == null ? null
                : loadUsers(List.of(order.getAssigneeId())).get(order.getAssigneeId());
        return WorkOrderActionVO.builder()
                .id(order.getId())
                .orderNo(order.getOrderNo())
                .status(order.getStatus())
                .statusLabel(RepairSupport.statusLabel(order.getStatus()))
                .priority(order.getPriority())
                .priorityLabel(RepairSupport.priorityLabel(order.getPriority()))
                .assigneeId(order.getAssigneeId())
                .assigneeName(assignee == null ? null : assignee.getRealName())
                .overdue(RepairSupport.overdue(order, LocalDateTime.now()))
                .version(order.getVersion())
                .downtimeMinutes(order.getDowntimeMinutes())
                .build();
    }

    // ------------------------------------------------------------------ 内部

    private void applyScope(LambdaQueryWrapper<RpWorkOrder> wrapper, LoginUser user, boolean ignoreTechnicianScope) {
        if (user.hasGlobalDataScope()) {
            return;
        }
        if (user.isTechnician() && !ignoreTechnicianScope) {
            wrapper.eq(RpWorkOrder::getAssigneeId, user.userId());
            return;
        }
        if (user.deptId() == null) {
            wrapper.eq(RpWorkOrder::getDeptId, -1L);
            return;
        }
        wrapper.eq(RpWorkOrder::getDeptId, user.deptId());
    }

    private void applyFilters(LambdaQueryWrapper<RpWorkOrder> wrapper, WorkOrderQuery query) {
        if (query.getOrderNo() != null && !query.getOrderNo().isBlank()) {
            wrapper.like(RpWorkOrder::getOrderNo, query.getOrderNo().trim());
        }
        if (query.getStatus() != null && !query.getStatus().isEmpty()) {
            wrapper.in(RpWorkOrder::getStatus, query.getStatus());
        }
        if (query.getPriority() != null && !query.getPriority().isBlank()) {
            wrapper.eq(RpWorkOrder::getPriority, query.getPriority());
        }
        if (query.getAssigneeId() != null) {
            wrapper.eq(RpWorkOrder::getAssigneeId, query.getAssigneeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(RpWorkOrder::getDeptId, query.getDeptId());
        }
        if (query.getStartDate() != null) {
            wrapper.ge(RpWorkOrder::getCreatedAt, query.getStartDate().atStartOfDay());
        }
        if (query.getEndDate() != null) {
            wrapper.lt(RpWorkOrder::getCreatedAt, query.getEndDate().plusDays(1).atStartOfDay());
        }
        if (query.getEquipmentKeyword() != null && !query.getEquipmentKeyword().isBlank()) {
            String keyword = query.getEquipmentKeyword().trim();
            List<Long> equipmentIds = equipmentMapper.selectList(Wrappers.<EqEquipment>lambdaQuery()
                            .and(w -> w.like(EqEquipment::getName, keyword).or().like(EqEquipment::getCode, keyword)))
                    .stream().map(EqEquipment::getId).toList();
            if (equipmentIds.isEmpty()) {
                wrapper.eq(RpWorkOrder::getEquipmentId, -1L);
            } else {
                wrapper.in(RpWorkOrder::getEquipmentId, equipmentIds);
            }
        }
        if (Boolean.TRUE.equals(query.getOverdueOnly())) {
            wrapper.apply(OVERDUE_SQL);
        }
    }

    private void applySort(LambdaQueryWrapper<RpWorkOrder> wrapper, WorkOrderQuery query) {
        String sort = query.getSort() == null ? "default" : query.getSort();
        switch (sort) {
            case "createdAt_asc" -> wrapper.orderByAsc(RpWorkOrder::getCreatedAt);
            case "priority" -> wrapper.last(
                    "ORDER BY FIELD(priority, 'URGENT', 'NORMAL', 'LOW'), created_at DESC, id DESC");
            default -> wrapper.last("ORDER BY " + OVERDUE_SQL + " DESC, created_at DESC, id DESC");
        }
    }

    private PageResult<WorkOrderRowVO> doPage(WorkOrderQuery query, LambdaQueryWrapper<RpWorkOrder> wrapper) {
        Page<RpWorkOrder> page = workOrderMapper.selectPage(
                new Page<>(query.normalizedPageNum(), query.normalizedPageSize()), wrapper);
        List<RpWorkOrder> orders = page.getRecords();
        if (orders.isEmpty()) {
            return PageResult.of(List.of(), page.getTotal(), page.getCurrent(), page.getSize());
        }
        Map<Long, EqEquipment> equipments = equipmentMapper.selectBatchIds(
                        orders.stream().map(RpWorkOrder::getEquipmentId).distinct().toList())
                .stream().collect(Collectors.toMap(EqEquipment::getId, Function.identity(), (a, b) -> a));
        Map<Long, SysUser> assignees = loadUsers(orders.stream().map(RpWorkOrder::getAssigneeId)
                .filter(java.util.Objects::nonNull).distinct().toList());
        Map<Long, SysDepartment> departments = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(SysDepartment::getId, Function.identity(), (a, b) -> a));
        Map<Long, RpRequest> requests = requestMapper.selectList(Wrappers.<RpRequest>lambdaQuery()
                        .in(RpRequest::getId, orders.stream().map(RpWorkOrder::getRequestId)
                                .filter(java.util.Objects::nonNull).distinct().toList()))
                .stream().collect(Collectors.toMap(RpRequest::getId, Function.identity(), (a, b) -> a));

        LocalDateTime now = LocalDateTime.now();
        List<WorkOrderRowVO> rows = orders.stream().map(order -> {
            EqEquipment equipment = equipments.get(order.getEquipmentId());
            SysUser assignee = order.getAssigneeId() == null ? null : assignees.get(order.getAssigneeId());
            SysDepartment department = departments.get(order.getDeptId());
            RpRequest request = order.getRequestId() == null ? null : requests.get(order.getRequestId());
            return WorkOrderRowVO.builder()
                    .id(order.getId())
                    .orderNo(order.getOrderNo())
                    .orderType(order.getOrderType())
                    .equipmentId(order.getEquipmentId())
                    .equipmentName(equipment == null ? null : equipment.getName())
                    .equipmentCode(equipment == null ? null : equipment.getCode())
                    .deptId(order.getDeptId())
                    .deptName(department == null ? null : department.getName())
                    .status(order.getStatus())
                    .statusLabel(RepairSupport.statusLabel(order.getStatus()))
                    .priority(order.getPriority())
                    .priorityLabel(RepairSupport.priorityLabel(order.getPriority()))
                    .assigneeId(order.getAssigneeId())
                    .assigneeName(assignee == null ? null : assignee.getRealName())
                    .assignedAt(order.getAssignedAt())
                    .createdAt(order.getCreatedAt())
                    .downtime(request != null && request.downtimeOn())
                    .overdue(RepairSupport.overdue(order, now))
                    .shortage(order.shortageOn())
                    .build();
        }).toList();
        return PageResult.of(rows, page.getTotal(), page.getCurrent(), page.getSize());
    }

    private List<String> allowedActions(RpWorkOrder order, RpRequest request, LoginUser user) {
        List<String> actions = new ArrayList<>();
        WorkOrderStatus status = WorkOrderStatus.valueOf(order.getStatus());
        boolean assignedToMe = user.userId().equals(order.getAssigneeId());
        if (user.isEquipManager()) {
            if (status == WorkOrderStatus.PENDING) {
                actions.add(WorkOrderAction.ASSIGN.name());
            }
            if (status == WorkOrderStatus.ASSIGNED) {
                actions.add(WorkOrderAction.REASSIGN.name());
            }
            if (!status.isTerminal()) {
                actions.add(WorkOrderAction.CANCEL.name());
                actions.add(WorkOrderAction.PRIORITY_CHANGE.name());
            }
            if (status == WorkOrderStatus.WAITING_CONFIRM) {
                actions.add(WorkOrderAction.CONFIRM.name());
                actions.add(WorkOrderAction.REJECT.name());
            }
        }
        if (user.isTechnician() && assignedToMe) {
            if (status == WorkOrderStatus.ASSIGNED) {
                actions.add(WorkOrderAction.ACCEPT.name());
            }
            if (status == WorkOrderStatus.IN_PROGRESS) {
                actions.add(WorkOrderAction.COMPLETE.name());
                actions.add(WorkOrderAction.SHORTAGE.name());
            }
            if (status == WorkOrderStatus.WAITING_CONFIRM) {
                actions.add(WorkOrderAction.SHORTAGE.name());
            }
        }
        if (status == WorkOrderStatus.WAITING_CONFIRM && user.supervisor()
                && order.getDeptId() != null && order.getDeptId().equals(user.deptId())) {
            actions.add(WorkOrderAction.CONFIRM.name());
            actions.add(WorkOrderAction.REJECT.name());
        }
        boolean reporter = request != null && user.userId().equals(request.getReporterId());
        if (reporter && !user.isEquipManager()
                && (status == WorkOrderStatus.PENDING || status == WorkOrderStatus.ASSIGNED)) {
            actions.add(WorkOrderAction.CANCEL.name());
        }
        return actions.stream().distinct().sorted(Comparator.naturalOrder()).toList();
    }

    private void ensureVisible(RpWorkOrder order, LoginUser user) {
        if (user.hasGlobalDataScope()) {
            return;
        }
        if (user.isTechnician()) {
            if (!user.userId().equals(order.getAssigneeId())) {
                throw new BizException(ErrorCode.FORBIDDEN, "无权查看他人的工单");
            }
            return;
        }
        if (user.deptId() == null || !user.deptId().equals(order.getDeptId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权查看其他车间的工单");
        }
    }

    private EquipmentVO safeEquipmentDetail(Long equipmentId) {
        try {
            return equipmentService.detail(equipmentId);
        } catch (BizException ex) {
            return null;
        }
    }

    private RpWorkOrder requireOrder(Long id) {
        RpWorkOrder order = workOrderMapper.selectById(id);
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "工单不存在");
        }
        return order;
    }

    private Map<Long, SysUser> loadUsers(List<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return userMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity(), (a, b) -> a));
    }

    private String nameOf(Map<Long, SysUser> users, Long id) {
        if (id == null) {
            return null;
        }
        SysUser user = users.get(id);
        return user == null ? null : user.getRealName();
    }
}
