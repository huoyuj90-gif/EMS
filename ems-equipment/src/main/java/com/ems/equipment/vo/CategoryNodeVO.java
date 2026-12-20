package com.ems.equipment.vo;

import lombok.Builder;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 设备分类树节点。
 */
@Data
@Builder
public class CategoryNodeVO {

    private Long id;
    private Long parentId;
    private String name;
    private String code;
    private Integer sortOrder;
    private Long equipmentCount;

    @Builder.Default
    private List<CategoryNodeVO> children = new ArrayList<>();
}
