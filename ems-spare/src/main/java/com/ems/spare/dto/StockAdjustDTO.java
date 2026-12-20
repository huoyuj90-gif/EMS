package com.ems.spare.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 库存调整（《03》8）：IN 入库传正数；ADJUST 盘盈盘亏 V1.0 传**差值**（可正可负），不得导致库存为负。
 */
@Data
public class StockAdjustDTO {

    @NotBlank(message = "请选择调整类型")
    private String changeType;

    @NotNull(message = "请填写调整数量")
    private Integer quantity;

    private String remark;
}
