package com.ems.spare.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 备件领用（《03》8）：工单 + 备件 + 数量，单价由服务端按当前台账快照。
 */
@Data
public class UsageCreateDTO {

    @NotNull(message = "请选择工单")
    private Long workOrderId;

    @NotNull(message = "请选择备件")
    private Long partId;

    @NotNull(message = "请填写领用数量")
    @Min(value = 1, message = "领用数量至少为 1")
    private Integer quantity;
}
