package com.ems.schedule.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 值班表（sch_duty）。唯一键 uk_duty_date_tech 保证同一技术员同日只有一条。
 */
@Data
@TableName("sch_duty")
public class SchDuty {

    @TableId(type = IdType.AUTO)
    private Long id;

    private LocalDate dutyDate;

    private Long technicianId;

    private String remark;

    private Long createdBy;

    private LocalDateTime createdAt;
}
