package com.ems.repair.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 取消工单入参（《03》6.2）：
 * 维修中 / 待确认且勾选停机时必须显式给出 equipmentRestored。
 */
@Data
public class CancelDTO {

    @NotBlank(message = "请填写取消原因")
    @Size(max = 255, message = "取消原因不能超过 255 字")
    private String reason;

    /** true=设备已恢复运行，false=保持维修中；PENDING/ASSIGNED 可缺省 */
    private Boolean equipmentRestored;
}
