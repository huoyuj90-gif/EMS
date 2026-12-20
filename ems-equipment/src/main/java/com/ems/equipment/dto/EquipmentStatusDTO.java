package com.ems.equipment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 设备状态操作：只允许 STOPPED / SCRAPPED / RUNNING 三个目标值（《03》4.2）。
 */
@Data
public class EquipmentStatusDTO {

    @NotBlank(message = "不能为空")
    private String targetStatus;

    @Size(max = 255, message = "最多 255 个字符")
    private String remark;
}
