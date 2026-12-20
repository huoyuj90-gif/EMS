package com.ems.equipment.vo;

import lombok.Builder;
import lombok.Data;

/**
 * 扫码入口响应（《03》4.2）：activityOrder 非空时前端展示工单摘要而不是报修表单。
 */
@Data
@Builder
public class ScanVO {

    private EquipmentVO equipment;
    private ActiveOrderBrief activeOrder;
}
