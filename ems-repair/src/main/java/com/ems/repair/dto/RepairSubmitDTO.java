package com.ems.repair.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 提交报修入参（《03》5.1）。
 */
@Data
public class RepairSubmitDTO {

    @NotNull(message = "请选择设备")
    private Long equipmentId;

    @NotBlank(message = "请填写故障描述")
    @Size(max = 1000, message = "故障描述不能超过 1000 字")
    private String faultDesc;

    /** URGENT / NORMAL / LOW，缺省 NORMAL */
    private String priority;

    /** 是否勾选「设备已停机」 */
    private Boolean isDowntime;

    @Size(max = 3, message = "照片最多 3 张")
    private List<String> photos;
}
