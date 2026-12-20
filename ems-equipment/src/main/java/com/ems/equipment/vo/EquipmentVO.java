package com.ems.equipment.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 设备视图（列表 / 详情 / 扫码共用）。activeOrder 仅在详情与扫码时填充。
 */
@Data
@Builder
public class EquipmentVO {

    private Long id;
    private String code;
    private String name;
    private Long categoryId;
    private String categoryName;
    private Long locationId;
    private String locationPath;
    private Long deptId;
    private String deptName;
    private String model;
    private String manufacturer;
    private LocalDate purchaseDate;
    private String status;
    private String statusLabel;
    private Boolean manualMaintenance;
    private String qrCodeUrl;
    private String remark;
    private LocalDateTime createdAt;
    private ActiveOrderBrief activeOrder;
}
