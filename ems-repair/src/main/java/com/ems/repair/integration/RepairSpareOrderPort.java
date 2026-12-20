package com.ems.repair.integration;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ems.common.api.ErrorCode;
import com.ems.common.enums.WorkOrderStatus;
import com.ems.common.exception.BizException;
import com.ems.repair.entity.RpWorkOrder;
import com.ems.repair.mapper.RpWorkOrderMapper;
import com.ems.repair.support.RepairSupport;
import com.ems.spare.spi.SpareOrderPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * ems-spare 的工单端口实现（ems-repair 依赖 ems-spare，反向只能在实现侧）。
 * 领用前置校验集中在此，避免备件域直接读写 rp_work_order。
 */
@Component
@RequiredArgsConstructor
public class RepairSpareOrderPort implements SpareOrderPort {

    private final RpWorkOrderMapper workOrderMapper;

    @Override
    public void assertUsableForUsage(Long workOrderId, Long userId) {
        RpWorkOrder order = workOrderMapper.selectById(workOrderId);
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "工单不存在");
        }
        String status = order.getStatus();
        if (!WorkOrderStatus.IN_PROGRESS.name().equals(status)
                && !WorkOrderStatus.WAITING_CONFIRM.name().equals(status)) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "当前工单状态为「" + RepairSupport.statusLabel(status) + "」，无法领用备件");
        }
        if (!userId.equals(order.getAssigneeId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权为他人的工单领用备件");
        }
    }

    @Override
    public Map<Long, String> orderNos(Collection<Long> workOrderIds) {
        if (workOrderIds == null || workOrderIds.isEmpty()) {
            return Map.of();
        }
        List<RpWorkOrder> orders = workOrderMapper.selectList(Wrappers.<RpWorkOrder>lambdaQuery()
                .in(RpWorkOrder::getId, workOrderIds));
        return orders.stream().collect(Collectors.toMap(RpWorkOrder::getId, RpWorkOrder::getOrderNo,
                (a, b) -> a));
    }
}
