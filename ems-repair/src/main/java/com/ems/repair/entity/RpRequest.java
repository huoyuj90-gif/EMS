package com.ems.repair.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 报修单（rp_request）。photos 以 JSON 字符串存放，避免为 3 张图引入 JSON 类型处理器。
 */
@Data
@TableName("rp_request")
public class RpRequest {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** BX-yyyyMMdd-xxxx */
    private String requestNo;

    private Long equipmentId;

    /** 冗余车间，用于数据权限过滤 */
    private Long deptId;

    private Long reporterId;

    private String faultDesc;

    /** URGENT / NORMAL / LOW */
    private String priority;

    private Integer isDowntime;

    private LocalDateTime downtimeStart;

    /** JSON 数组字符串，最多 3 张 */
    private String photos;

    /** SUBMITTED / CANCELLED */
    private String status;

    private String cancelReason;

    private LocalDateTime cancelledAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public boolean downtimeOn() {
        return isDowntime != null && isDowntime == 1;
    }
}
