package com.ems.repair.service.impl;

import com.ems.common.api.ErrorCode;
import com.ems.common.enums.WorkOrderAction;
import com.ems.common.enums.WorkOrderStatus;
import com.ems.common.exception.BizException;
import com.ems.equipment.entity.EqEquipment;
import com.ems.equipment.mapper.EqEquipmentMapper;
import com.ems.repair.entity.RpWorkOrder;
import com.ems.repair.entity.RpWorkOrderLog;
import com.ems.repair.mapper.AssigneeLoad;
import com.ems.repair.mapper.RpWorkOrderLogMapper;
import com.ems.repair.mapper.RpWorkOrderMapper;
import com.ems.repair.service.DispatchService;
import com.ems.repair.service.NotifyService;
import com.ems.schedule.mapper.SchDispatchCursorMapper;
import com.ems.schedule.service.DutyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 自动派工实现（《04》2 节），AC-06 的判定顺序：
 * <ol>
 *   <li>当日无值班技术员 → 保持 PENDING，通知全体设备管理员；</li>
 *   <li>按「在手单量（ASSIGNED+IN_PROGRESS）」求最小值，仅保留负载最小者；</li>
 *   <li>并列时用当日游标行锁决定：取 ID 大于游标的第一个，无则回绕最小；</li>
 *   <li>派工成功必然推进游标；人工派工 / 转派不调用本类。</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DispatchServiceImpl implements DispatchService {

    private final DutyService dutyService;
    private final SchDispatchCursorMapper cursorMapper;
    private final RpWorkOrderMapper workOrderMapper;
    private final RpWorkOrderLogMapper logMapper;
    private final NotifyService notifyService;
    private final EqEquipmentMapper equipmentMapper;

    @Override
    @Transactional
    public Long autoDispatch(RpWorkOrder order, LocalDateTime now) {
        LocalDate dutyDate = now.toLocalDate();
        List<Long> candidates = dutyService.enabledTechnicianIds(dutyDate);
        if (candidates.isEmpty()) {
            String equipmentName = equipmentName(order.getEquipmentId());
            notifyService.sendToEquipManagers("ORDER_PENDING_DISPATCH", "工单待人工调度",
                    "设备 " + equipmentName + " 故障报修今日无值班人员，请尽快调度（" + order.getOrderNo() + "）",
                    "WORK_ORDER", order.getId());
            log.warn("[dispatch] 今日无值班技术员，工单 {} 保持待派工", order.getOrderNo());
            return null;
        }

        Map<Long, Integer> load = new HashMap<>();
        for (AssigneeLoad row : workOrderMapper.countInHandByAssignees(candidates)) {
            load.put(row.getAssigneeId(), row.getCnt() == null ? 0 : row.getCnt());
        }
        int minLoad = candidates.stream().mapToInt(id -> load.getOrDefault(id, 0)).min().orElse(0);
        List<Long> ties = candidates.stream()
                .filter(id -> load.getOrDefault(id, 0) == minLoad)
                .sorted(Comparator.naturalOrder())
                .toList();

        Long chosen;
        if (ties.size() == 1) {
            chosen = ties.get(0);
        } else {
            cursorMapper.insertIgnore(dutyDate);
            Long last = cursorMapper.selectForUpdate(dutyDate);
            long lastId = last == null ? 0L : last;
            chosen = ties.stream().filter(id -> id > lastId).findFirst().orElse(ties.get(0));
            log.info("[dispatch] 并列 {} 人，游标={} -> 选中 {}", ties.size(), lastId, chosen);
        }

        order.setStatus(WorkOrderStatus.ASSIGNED.name());
        order.setAssigneeId(chosen);
        order.setAssignedAt(now);
        int rows = workOrderMapper.updateById(order);
        if (rows != 1) {
            throw new BizException(ErrorCode.CONFLICT, "工单已被他人更新，请刷新后重试");
        }
        cursorMapper.upsertLastTechnician(dutyDate, chosen);
        writeLog(order.getId(), WorkOrderAction.ASSIGN, WorkOrderStatus.PENDING.name(),
                WorkOrderStatus.ASSIGNED.name(), 0L, "自动派工");

        String equipmentName = equipmentName(order.getEquipmentId());
        notifyService.send(List.of(chosen), "ORDER_DISPATCHED", "新的派工单",
                "设备 " + equipmentName + " 故障报修已派给您（" + order.getOrderNo() + "）",
                "WORK_ORDER", order.getId());
        log.info("[dispatch] 工单 {} 自动派给技术员 {}", order.getOrderNo(), chosen);
        return chosen;
    }

    private String equipmentName(Long equipmentId) {
        EqEquipment equipment = equipmentMapper.selectById(equipmentId);
        return equipment == null ? "（未知设备）" : equipment.getName();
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
