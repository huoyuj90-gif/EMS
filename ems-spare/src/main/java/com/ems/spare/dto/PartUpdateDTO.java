package com.ems.spare.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 修改备件（《03》8）：只允许改名称、规格、单位、单价、安全库存，**不改库存**。
 */
@Data
public class PartUpdateDTO {

    @NotBlank(message = "请填写备件名称")
    @Size(max = 64, message = "备件名称不超过 64 字")
    private String name;

    @Size(max = 128, message = "规格型号不超过 128 字")
    private String spec;

    @Size(max = 16, message = "单位不超过 16 字")
    private String unit;

    @NotNull(message = "请填写单价")
    @DecimalMin(value = "0", message = "单价不能为负")
    private BigDecimal price;

    @Min(value = 0, message = "安全库存不能为负")
    private Integer safetyStock;
}
