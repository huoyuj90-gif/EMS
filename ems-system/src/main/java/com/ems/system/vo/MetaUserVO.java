package com.ems.system.vo;

import lombok.Builder;
import lombok.Data;

/**
 * 下拉选择器用的用户精简信息（派工、排班、主管）。
 */
@Data
@Builder
public class MetaUserVO {

    private Long id;
    private String username;
    private String realName;
    private Long deptId;
    private String deptName;
}
