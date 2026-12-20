package com.ems.repair.mapper;

import lombok.Data;

/**
 * 在手工单量聚合行（《04》2 节 SQL-1）。
 */
@Data
public class AssigneeLoad {

    private Long assigneeId;

    private Integer cnt;
}
