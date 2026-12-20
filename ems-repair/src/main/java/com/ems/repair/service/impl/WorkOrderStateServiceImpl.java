package com.ems.repair.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ems.common.api.ErrorCode;
import com.ems.common.context.UserContext;
import com.ems.common.enums.EquipmentStatus;
import com.ems.common.enums.RequestStatus;
import com.ems.common.enums.SupplementStatus;
import com.ems.common.enums.WorkOrderAction;
import com.ems.common.enums.WorkOrderStatus;
import com.ems.common.exception.BizException;
import com.ems.common.security.LoginUser;
import com.ems.common.security.Role;
import com.ems.equipment.entity.EqEquipment;
import com.ems.equipment.mapper.EqEquipmentMapper;
import com.ems.equipment.service.EquipmentStatusService;
import com.ems.repair.dto.AssignDTO;
import com.ems.repair.dto.CancelDTO;
import com.ems.repair.entity.RpRequest;
import com.ems.repair.entity.RpSupplement;
import com.ems.repair.entity.RpWorkOrder;
import com.ems.repair.entity.RpWorkOrderLog;
import com.ems.repair.mapper.RpEquipmentLockMapper;
import com.ems.repair.mapper.RpRequestMapper;
import com.ems.repair.mapper.RpSupplementMapper;
import com.ems.repair.mapper.RpWorkOrderLogMapper;
import com.ems.repair.mapper.RpWorkOrderMapper;
import com.ems.repair.service.NotifyService;
import com.ems.repair.service.WorkOrderStateService;
import com.ems.system.entity.SysUser;
import com.ems.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 工单状态机实现（《04》3 / 6）。并发一致性依赖 MyBatis-Plus 乐观锁：updateById 影响 0 行即 409。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkOrderStateServiceImpl implements WorkOrderStateService {

    private final RpWorkOrderMapper workOrderMapper;
    private final RpWorkOrderLogMapper logMapper;
    private final RpRequestMapper requestMapper;
    private final RpSupplementMapper supplementMapper;
    private final RpEquipmentLockMapper lockMapper;
    private final SysUserMapper userMapper;
    private final EqEquipmentMapper equipmentMapper;
    private final EquipmentStatusService equipmentStatusService;
    private final NotifyService notifyService;

    @Override
    @Transactional
    public RpWorkOrder assign(Long orderId, AssignDTO dto) {
        RpWorkOrder order = requireOrder(orderId);
        LoginUser user = UserContext.require();
        requireManager(user);
        requireStatus(order, WorkOrderStatus.PENDING, WorkOrderAction.ASSIGN);
        SysUser assignee = requireTechnician(dto.getAssigneeId(), null);

        order.setStatus(WorkOrderStatus.ASSIGNED.name());
        order.setAssigneeId(assignee.getId());
        order.setAssignedAt(LocalDateTime.now());
        updateOrConflict(order);
        writeLog(order.getId(), WorkOrderAction.ASSIGN, WorkOrderStatus.PENDING.name(),
                WorkOrderStatus.ASSIGNED.name(), user.userId(),
                hasText(dto.getRemark()) ? dto.getRemark() : "人工派工");
        notifyService.send(List.of(assignee.getId()), "ORDER_DISPATCHED", "新的派工单",
                "设备 " + equipmentName(order.getEquipmentId()) + " 故障报修已派给您（" + order.getOrderNo() + "）",
                "WORK_ORDER", order.getId());
        log.info("[work-order] {} 人工派工给 {}", order.getOrderNo(), assignee.getId());
        return order;
    }

    @Override
    @Transactional
    public RpWorkOrder reassign(Long orderId, AssignDTO dto) {
        RpWorkOrder order = requireOrder(orderId);
        LoginUser user = UserContext.require();
        requireManager(user);
        requireStatus(order, WorkOrderStatus.ASSIGNED, WorkOrderAction.REASSIGN);
        SysUser assignee = requireTechnician(dto.getAssigneeId(), order.getAssigneeId());

        order.setAssigneeId(assignee.getId());
        updateOrConflict(order);
        writeLog(order.getId(), WorkOrderAction.REASSIGN, WorkOrderStatus.ASSIGNED.name(),
                WorkOrderStatus.ASSIGNED.name(), user.userId(),
                hasText(dto.getRemark()) ? dto.getRemark() : "转派");
        notifyService.send(List.of(assignee.getId()), "ORDER_REASSIGNED", "工单已转派",
                "工单 " + order.getOrderNo() + "（设备 " + equipmentName(order.getEquipmentId()) + "）已转派给您",
                "WORK_ORDER", order.getId());
        log.info("[work-order] {} 转派给 {}", order.getOrderNo(), assignee.getId());
        return order;
    }

    @Override
    @Transactional
    public RpWorkOrder accept(Long orderId) {
        RpWorkOrder order = requireOrder(orderId);
        LoginUser user = UserContext.require();
        requireStatus(order, WorkOrderStatus.ASSIGNED, WorkOrderAction.ACCEPT);
        if (!user.userId().equals(order.getAssigneeId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权操作他人的工单");
        }
        order.setStatus(WorkOrderStatus.IN_PROGRESS.name());
        order.setAcceptedAt(LocalDateTime.now());
        updateOrConflict(order);
        writeLog(order.getId(), WorkOrderAction.ACCEPT, WorkOrderStatus.ASSIGNED.name(),
                WorkOrderStatus.IN_PROGRESS.name(), user.userId(), null);
        log.info("[work-order] {} 已被技术员 {} 接单", order.getOrderNo(), user.userId());
        return order;
    }

    @Override
    @Transactional
    public RpWorkOrder cancel(Long orderId, CancelDTO dto) {
        RpWorkOrder order = requireOrder(orderId);
        LoginUser user = UserContext.require();
        WorkOrderStatus from = statusOf(order);
        if (from.isTerminal()) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "当前工单状态为「" + from.getLabel() + "」，无法执行「取消工单」");
        }
        RpRequest request = order.getRequestId() == null ? null : requestMapper.selectById(order.getRequestId());
        boolean reporterMe = request != null && user.userId().equals(request.getReporterId());
        boolean manager = user.isEquipManager();
        if (!manager) {
            if (!reporterMe) {
                throw new BizException(ErrorCode.FORBIDDEN, "无权取消他人的工单");
            }
            if (from != WorkOrderStatus.PENDING && from != WorkOrderStatus.ASSIGNED) {
                throw new BizException(ErrorCode.FORBIDDEN, "工单已开工，请由设备管理员取消");
            }
        }

        boolean downtime = request != null && request.downtimeOn();
        boolean needEquipmentChoice = downtime
                && (from == WorkOrderStatus.IN_PROGRESS || from == WorkOrderStatus.WAITING_CONFIRM);
        boolean restored;
        if (needEquipmentChoice) {
            if (dto.getEquipmentRestored() == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "请选择设备是否已恢复运行");
            }
            restored = dto.getEquipmentRestored();
        } else {
            restored = true;
        }

        LocalDateTime now = LocalDateTime.now();
        order.setStatus(WorkOrderStatus.CANCELLED.name());
        order.setCancelledAt(now);
        order.setCancelReason(dto.getReason());
        order.setEquipmentRestored(restored ? 1 : 0);
        updateOrConflict(order);

        // 锁释放与设备状态收尾（《04》第 6 节）
        lockMapper.deleteById(order.getEquipmentId());
        if (restored) {
            equipmentMapper.update(null, Wrappers.<EqEquipment>lambdaUpdate()
                    .eq(EqEquipment::getId, order.getEquipmentId())
                    .set(EqEquipment::getManualMaintenance, 0));
            equipmentStatusService.recalc(order.getEquipmentId());
        } else {
            equipmentMapper.update(null, Wrappers.<EqEquipment>lambdaUpdate()
                    .eq(EqEquipment::getId, order.getEquipmentId())
                    .notIn(EqEquipment::getStatus,
                            EquipmentStatus.STOPPED.name(), EquipmentStatus.SCRAPPED.name())
                    .set(EqEquipment::getManualMaintenance, 1)
                    .set(EqEquipment::getStatus, EquipmentStatus.MAINTENANCE.name()));
        }

        if (request != null && RequestStatus.SUBMITTED.name().equals(request.getStatus())) {
            requestMapper.update(null, Wrappers.<RpRequest>lambdaUpdate()
                    .eq(RpRequest::getId, request.getId())
                    .set(RpRequest::getStatus, RequestStatus.CANCELLED.name())
                    .set(RpRequest::getCancelReason, dto.getReason())
                    .set(RpRequest::getCancelledAt, now));
        }

        invalidateSupplements(order.getId(), dto.getReason());

        if (manager && request != null && !user.userId().equals(request.getReporterId())) {
            notifyService.send(List.of(request.getReporterId()), "ORDER_CANCELLED", "工单已取消",
                    "您报修的设备 " + equipmentName(order.getEquipmentId()) + " 工单（" + order.getOrderNo()
                            + "）已被设备管理员取消：" + dto.getReason(),
                    "WORK_ORDER", order.getId());
        }
        writeLog(order.getId(), WorkOrderAction.CANCEL, from.name(),
                WorkOrderStatus.CANCELLED.name(), user.userId(), dto.getReason());
        log.info("[work-order] {} 取消，restored={}，操作人 {}", order.getOrderNo(), restored, user.userId());
        return order;
    }

    // ------------------------------------------------------------------ 内部

    /** 补充报修置 INVALID 并逐个通知申请人（《04》第 6 节）。 */
    private void invalidateSupplements(Long orderId, String reason) {
        List<RpSupplement> pending = supplementMapper.selectList(Wrappers.<RpSupplement>lambdaQuery()
                .eq(RpSupplement::getWorkOrderId, orderId)
                .eq(RpSupplement::getStatus, SupplementStatus.PENDING_APPROVAL.name()));
        if (pending.isEmpty()) {
            return;
        }
        supplementMapper.update(null, Wrappers.<RpSupplement>lambdaUpdate()
                .eq(RpSupplement::getWorkOrderId, orderId)
                .eq(RpSupplement::getStatus, SupplementStatus.PENDING_APPROVAL.name())
                .set(RpSupplement::getStatus, SupplementStatus.INVALID.name()));
        for (RpSupplement supplement : pending) {
            notifyService.send(List.of(supplement.getApplicantId()), "SUPPLEMENT_INVALID", "补充报修已失效",
                    "原工单已取消，您的补充报修（" + supplement.getSupplementNo() + "）已失效，可重新报修"
                            + (hasText(reason) ? "（原因：" + reason + "）" : ""),
                    "SUPPLEMENT", supplement.getId());
        }
    }

    private RpWorkOrder requireOrder(Long orderId) {
        RpWorkOrder order = workOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "工单不存在");
        }
        return order;
    }

    private WorkOrderStatus statusOf(RpWorkOrder order) {
        try {
            return WorkOrderStatus.valueOf(order.getStatus());
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "工单状态数据异常：" + order.getStatus());
        }
    }

    private void requireStatus(RpWorkOrder order, WorkOrderStatus expected, WorkOrderAction action) {
        WorkOrderStatus current = statusOf(order);
        if (current != expected) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "当前工单状态为「" + current.getLabel() + "」，无法执行「" + action.getLabel() + "」");
        }
    }

    private void requireManager(LoginUser user) {
        if (!user.isEquipManager()) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅设备管理员可派工或转派");
        }
    }

    private SysUser requireTechnician(Long userId, Long currentAssigneeId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "技术员不存在");
        }
        if (!Role.TECHNICIAN.name().equals(user.getRole())) {
            throw new BizException(ErrorCode.BAD_REQUEST, user.getRealName() + " 不是技术员");
        }
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw new BizException(ErrorCode.BAD_REQUEST, user.getRealName() + " 已停用");
        }
        if (currentAssigneeId != null && currentAssigneeId.equals(userId)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "目标技术员与当前技术员相同，无需转派");
        }
        return user;
    }

    private void updateOrConflict(RpWorkOrder order) {
        int rows = workOrderMapper.updateById(order);
        if (rows != 1) {
            throw new BizException(ErrorCode.CONFLICT, "工单已被他人更新，请刷新后重试");
        }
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

    private String equipmentName(Long equipmentId) {
        EqEquipment equipment = equipmentMapper.selectById(equipmentId);
        return equipment == null ? "（未知设备）" : equipment.getName();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
