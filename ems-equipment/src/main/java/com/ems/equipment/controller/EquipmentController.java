package com.ems.equipment.controller;

import com.ems.common.api.PageResult;
import com.ems.common.api.Result;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import com.ems.equipment.dto.EquipmentDTO;
import com.ems.equipment.dto.EquipmentQuery;
import com.ems.equipment.dto.EquipmentStatusDTO;
import com.ems.equipment.service.EquipmentService;
import com.ems.equipment.vo.EquipmentStatusVO;
import com.ems.equipment.vo.EquipmentVO;
import com.ems.equipment.vo.ScanVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 设备台账接口（《03》4.2）。列表与详情按数据范围（OPERATOR / TECHNICIAN 限本车间）。
 */
@RestController
@RequestMapping("/api/equipments")
@RequiredArgsConstructor
public class EquipmentController {

    private final EquipmentService equipmentService;

    @GetMapping
    public Result<PageResult<EquipmentVO>> page(EquipmentQuery query) {
        return Result.ok(equipmentService.page(query));
    }

    /** H5 扫码入口：code 为设备编码，返回设备 + 活动工单摘要。 */
    @GetMapping("/scan")
    public Result<ScanVO> scan(@RequestParam String code) {
        return Result.ok(equipmentService.scan(code));
    }

    @GetMapping("/{id}")
    public Result<EquipmentVO> detail(@PathVariable Long id) {
        return Result.ok(equipmentService.detail(id));
    }

    @PostMapping
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<EquipmentVO> create(@RequestBody @Valid EquipmentDTO dto) {
        return Result.ok(equipmentService.create(dto));
    }

    @PutMapping("/{id}")
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<EquipmentVO> update(@PathVariable Long id, @RequestBody @Valid EquipmentDTO dto) {
        return Result.ok(equipmentService.update(id, dto));
    }

    @DeleteMapping("/{id}")
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<Void> delete(@PathVariable Long id) {
        equipmentService.delete(id);
        return Result.ok();
    }

    @PutMapping("/{id}/status")
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<EquipmentStatusVO> changeStatus(@PathVariable Long id, @RequestBody @Valid EquipmentStatusDTO dto) {
        return Result.ok(equipmentService.changeStatus(id, dto));
    }

    /** 返回 PNG 图片流，内容为 H5 扫码报修入口。 */
    @GetMapping(value = "/{id}/qrcode", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> qrCode(@PathVariable Long id) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .body(equipmentService.qrCodePng(id));
    }
}
