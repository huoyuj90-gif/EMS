package com.ems.repair.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 提交补充报修（《03》5.2）。针对已有活动工单，不创建工单、不占锁。
 */
@Data
public class SupplementCreateDTO {

    @NotNull(message = "请选择工单")
    private Long workOrderId;

    @NotBlank(message = "请填写补充说明")
    @Size(min = 5, max = 1000, message = "补充说明不少于 5 个字符且不超过 1000 字")
    private String supplementDesc;

    private List<String> photos;
}
