package com.ems.equipment.controller;

import com.ems.common.api.Result;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import com.ems.equipment.dto.CategoryDTO;
import com.ems.equipment.service.CategoryService;
import com.ems.equipment.vo.CategoryNodeVO;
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
 * 设备分类接口（《03》4.1）。
 */
@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    @GetMapping
    public Result<List<CategoryNodeVO>> tree() {
        return Result.ok(categoryService.tree());
    }

    @PostMapping
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<CategoryNodeVO> create(@RequestBody @Valid CategoryDTO dto) {
        return Result.ok(categoryService.create(dto));
    }

    @PutMapping("/{id}")
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<CategoryNodeVO> update(@PathVariable Long id, @RequestBody @Valid CategoryDTO dto) {
        return Result.ok(categoryService.update(id, dto));
    }

    @DeleteMapping("/{id}")
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<Void> delete(@PathVariable Long id) {
        categoryService.delete(id);
        return Result.ok();
    }
}
