package com.ems.equipment.controller;

import com.ems.common.api.Result;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import com.ems.equipment.dto.LocationDTO;
import com.ems.equipment.service.LocationService;
import com.ems.equipment.vo.LocationNodeVO;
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

import java.util.List;

/**
 * 位置接口（《03》4.1）：树查询登录即可，维护仅设备管理员。
 */
@RestController
@RequestMapping("/api/locations")
@RequiredArgsConstructor
public class LocationController {

    private final LocationService locationService;

    @GetMapping("/tree")
    public Result<List<LocationNodeVO>> tree() {
        return Result.ok(locationService.tree());
    }

    @PostMapping
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<LocationNodeVO> create(@RequestBody @Valid LocationDTO dto) {
        return Result.ok(locationService.create(dto));
    }

    @PutMapping("/{id}")
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<LocationNodeVO> update(@PathVariable Long id, @RequestBody @Valid LocationDTO dto) {
        return Result.ok(locationService.update(id, dto));
    }

    @DeleteMapping("/{id}")
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<Void> delete(@PathVariable Long id) {
        locationService.delete(id);
        return Result.ok();
    }
}
