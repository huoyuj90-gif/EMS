package com.ems.equipment.dto;

import com.ems.common.api.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 设备列表查询（《03》4.2）。locationId 传厂区/车间时包含其下全部产线。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class EquipmentQuery extends PageQuery {

    private String keyword;
    private Long deptId;
    private Long categoryId;
    private Long locationId;
    private String status;
}
