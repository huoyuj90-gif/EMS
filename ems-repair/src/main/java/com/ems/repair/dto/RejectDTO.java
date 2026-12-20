package com.ems.repair.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 驳回（《03》6.2）：原因必填，缺失返回 400「请填写驳回原因」。
 */
@Data
public class RejectDTO {

    @NotBlank(message = "请填写驳回原因")
    @Size(max = 255, message = "驳回原因不超过 255 字")
    private String reason;
}
