package com.ems.system.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 车间行：带用户数，便于管理员判断能否删除。
 */
@Data
@Builder
public class DepartmentVO {

    private Long id;
    private String name;
    private String code;
    private Integer sortOrder;
    private Integer status;
    private Long userCount;
    private LocalDateTime createdAt;
}
