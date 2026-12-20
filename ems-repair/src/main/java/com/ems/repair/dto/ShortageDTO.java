package com.ems.repair.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 缺件标记（《03》6.2）：状态不变，只置 shortage_flag 并通知设备管理员。
 */
@Data
public class ShortageDTO {

    @NotNull(message = "请选择是否缺件")
    private Boolean flag;

    @Size(max = 255, message = "缺件说明不超过 255 字")
    private String remark;
}
