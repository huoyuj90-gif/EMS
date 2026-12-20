package com.ems.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 车间新增 / 修改。code 仅在新增时必填，修改时不可变更。
 */
@Data
public class DepartmentDTO {

    @NotBlank(message = "不能为空")
    @Size(max = 64, message = "最多 64 个字符")
    private String name;

    @Pattern(regexp = "^$|^[A-Za-z0-9_-]{2,32}$", message = "需为 2~32 位字母、数字、下划线或短横线")
    private String code;

    private Integer sortOrder;

    private Integer status;
}
