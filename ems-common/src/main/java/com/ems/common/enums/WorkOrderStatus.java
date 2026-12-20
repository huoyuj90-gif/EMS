package com.ems.common.enums;

import lombok.Getter;

import java.util.List;

/**
 * 工单状态机状态。前四为活动工单（占用设备锁），后二为终态。
 */
@Getter
public enum WorkOrderStatus implements CodedEnum {

    PENDING("待派工"),
    ASSIGNED("已派工"),
    IN_PROGRESS("维修中"),
    WAITING_CONFIRM("待确认"),
    CLOSED("已关闭"),
    CANCELLED("已取消");

    private static final List<WorkOrderStatus> ACTIVE = List.of(PENDING, ASSIGNED, IN_PROGRESS, WAITING_CONFIRM);

    private final String label;

    WorkOrderStatus(String label) {
        this.label = label;
    }

    @Override
    public String getCode() {
        return name();
    }

    public boolean isActive() {
        return ACTIVE.contains(this);
    }

    public boolean isTerminal() {
        return !isActive();
    }
}
