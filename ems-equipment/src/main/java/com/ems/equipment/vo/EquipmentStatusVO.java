package com.ems.equipment.vo;

import lombok.Builder;
import lombok.Data;

/**
 * 设备状态操作结果。manualMaintenance 供前端在详情页展示「设备待恢复确认」提示。
 */
@Data
@Builder
public class EquipmentStatusVO {

    private Long id;
    private String code;
    private String status;
    private String statusLabel;
    private Boolean manualMaintenance;
}
