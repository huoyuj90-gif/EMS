package com.ems.spare.controller;

import com.ems.common.api.PageQuery;
import com.ems.common.api.PageResult;
import com.ems.common.api.Result;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import com.ems.spare.dto.PartCreateDTO;
import com.ems.spare.dto.PartQuery;
import com.ems.spare.dto.PartUpdateDTO;
import com.ems.spare.dto.StockAdjustDTO;
import com.ems.spare.service.PartService;
import com.ems.spare.vo.PartVO;
import com.ems.spare.vo.StockLogVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 备件台账接口（《03》8）。读：技术员只读；写：仅设备管理员。
 */
@RestController
@RequestMapping("/api/parts")
@RequiredArgsConstructor
public class PartController {

    private final PartService partService;

    @GetMapping
    public Result<PageResult<PartVO>> page(PartQuery query) {
        return Result.ok(partService.page(query));
    }

    @GetMapping("/{id}")
    public Result<PartVO> detail(@PathVariable Long id) {
        return Result.ok(partService.detail(id));
    }

    @PostMapping
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<PartVO> create(@RequestBody @Valid PartCreateDTO dto) {
        return Result.ok(partService.create(dto));
    }

    @PutMapping("/{id}")
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<PartVO> update(@PathVariable Long id, @RequestBody @Valid PartUpdateDTO dto) {
        return Result.ok(partService.update(id, dto));
    }

    @DeleteMapping("/{id}")
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<Void> delete(@PathVariable Long id) {
        partService.delete(id);
        return Result.ok(null);
    }

    @PostMapping("/{id}/stock-adjust")
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<PartVO> stockAdjust(@PathVariable Long id, @RequestBody @Valid StockAdjustDTO dto) {
        return Result.ok(partService.stockAdjust(id, dto));
    }

    @GetMapping("/{id}/logs")
    @RequireRole({Role.EQUIP_MANAGER, Role.ADMIN})
    public Result<PageResult<StockLogVO>> logs(@PathVariable Long id, PageQuery query) {
        return Result.ok(partService.logs(id, query));
    }
}
