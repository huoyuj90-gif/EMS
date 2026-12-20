package com.ems.system.dto;

import com.ems.common.api.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户列表查询参数（《03》3.1）：keyword 匹配用户名或姓名。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UserQuery extends PageQuery {

    private String keyword;
    private String role;
    private Long deptId;
    private Integer status;
}
