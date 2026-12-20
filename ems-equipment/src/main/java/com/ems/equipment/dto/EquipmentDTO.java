package com.ems.equipment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/**
 * 设备新增 / 修改（不含状态，状态只能由 PUT /status 的受限目标值变更）。
 */
@Data
public class EquipmentDTO {

    @NotBlank(message = "不能为空")
    @Size(max = 64, message = "最多 64 个字符")
    private String name;

    @NotNull(message = "不能为空")
    private Long categoryId;

    @NotNull(message = "不能为空")
    private Long locationId;

    @Size(max = 64, message = "最多 64 个字符")
    private String model;

    @Size(max = 64, message = "最多 64 个字符")
    private String manufacturer;

    private LocalDate purchaseDate;

    @Size(max = 255, message = "最多 255 个字符")
    private String remark;
}
