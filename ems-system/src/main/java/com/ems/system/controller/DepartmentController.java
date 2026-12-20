package com.ems.system.controller;

import com.ems.common.api.Result;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import com.ems.system.dto.DepartmentDTO;
import com.ems.system.service.DepartmentService;
import com.ems.system.vo.DepartmentVO;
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
 * 车间接口（《03》3.2）：列表登录即可（下拉选项），维护仅 ADMIN。
 */
@RestController
@RequestMapping("/api/system/departments")
@RequiredArgsConstructor
public class DepartmentController {

    private final DepartmentService departmentService;

    @GetMapping
    public Result<List<DepartmentVO>> list() {
        return Result.ok(departmentService.list());
    }

    @PostMapping
    @RequireRole(Role.ADMIN)
    public Result<DepartmentVO> create(@RequestBody @Valid DepartmentDTO dto) {
        return Result.ok(departmentService.create(dto));
    }

    @PutMapping("/{id}")
    @RequireRole(Role.ADMIN)
    public Result<DepartmentVO> update(@PathVariable Long id, @RequestBody @Valid DepartmentDTO dto) {
        return Result.ok(departmentService.update(id, dto));
    }

    @DeleteMapping("/{id}")
    @RequireRole(Role.ADMIN)
    public Result<Void> delete(@PathVariable Long id) {
        departmentService.delete(id);
        return Result.ok();
    }
}
