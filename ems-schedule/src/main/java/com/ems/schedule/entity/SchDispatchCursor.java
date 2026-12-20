package com.ems.schedule.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 轮询派工游标（sch_dispatch_cursor）。主键为日期，last_technician_id 初值 0，不能为 NULL。
 */
@Data
@TableName("sch_dispatch_cursor")
public class SchDispatchCursor {

    @TableId(value = "duty_date", type = IdType.INPUT)
    private LocalDate dutyDate;

    private Long lastTechnicianId;

    private LocalDateTime updatedAt;
}
