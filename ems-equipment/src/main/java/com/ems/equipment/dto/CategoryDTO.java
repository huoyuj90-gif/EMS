package com.ems.equipment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 设备分类新增 / 修改。code 为 2~8 位大写字母数字，创建后不可改（《03》4.1）。
 */
@Data
public class CategoryDTO {

    private Long parentId;

    @NotBlank(message = "不能为空")
    @Size(max = 64, message = "最多 64 个字符")
    private String name;

    @Pattern(regexp = "^$|^[A-Za-z0-9]{2,8}$", message = "需为 2~8 位字母或数字")
    private String code;

    private Integer sortOrder;
}
