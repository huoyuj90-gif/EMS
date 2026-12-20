package com.ems.equipment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 位置新增 / 修改。parentId=0 表示顶级厂区；修改时不允许改父级（《03》4.1）。
 */
@Data
public class LocationDTO {

    private Long parentId;

    @NotBlank(message = "不能为空")
    @Size(max = 64, message = "最多 64 个字符")
    private String name;

    @Pattern(regexp = "^$|^[A-Za-z0-9_-]{2,32}$", message = "需为 2~32 位字母、数字、下划线或短横线")
    private String code;

    private Integer sortOrder;
}
