package com.ems.equipment.vo;

import lombok.Builder;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 位置树节点（厂区 → 车间 → 产线）。
 */
@Data
@Builder
public class LocationNodeVO {

    private Long id;
    private Long parentId;
    private Integer level;
    private String levelLabel;
    private String name;
    private String code;
    private Integer sortOrder;
    private Long equipmentCount;

    @Builder.Default
    private List<LocationNodeVO> children = new ArrayList<>();
}
