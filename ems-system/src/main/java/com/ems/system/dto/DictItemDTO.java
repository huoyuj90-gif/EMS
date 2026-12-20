package com.ems.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 字典项新增 / 修改。typeCode + itemCode 唯一。
 */
@Data
public class DictItemDTO {

    @NotBlank(message = "不能为空")
    @Size(max = 32, message = "最多 32 个字符")
    private String typeCode;

    @NotBlank(message = "不能为空")
    @Size(max = 64, message = "最多 64 个字符")
    private String typeName;

    @NotBlank(message = "不能为空")
    @Size(max = 32, message = "最多 32 个字符")
    private String itemCode;

    @NotBlank(message = "不能为空")
    @Size(max = 64, message = "最多 64 个字符")
    private String itemLabel;

    private Integer sortOrder;

    private Integer status;

    @Size(max = 255, message = "最多 255 个字符")
    private String remark;
}
