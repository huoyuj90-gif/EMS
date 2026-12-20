package com.ems.system.controller;

import com.ems.common.api.PageResult;
import com.ems.common.api.Result;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import com.ems.system.dto.DictItemDTO;
import com.ems.system.dto.DictQuery;
import com.ems.system.service.DictService;
import com.ems.system.vo.DictItemVO;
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
 * 字典维护接口（《03》3.3），仅 ADMIN。
 */
@RestController
@RequestMapping("/api/system/dicts")
@RequiredArgsConstructor
@RequireRole(Role.ADMIN)
public class DictController {

    private final DictService dictService;

    @GetMapping
    public Result<PageResult<DictItemVO>> page(DictQuery query) {
        return Result.ok(dictService.page(query));
    }

    @PostMapping
    public Result<DictItemVO> create(@RequestBody @Valid DictItemDTO dto) {
        return Result.ok(dictService.create(dto));
    }

    @PutMapping("/{id}")
    public Result<DictItemVO> update(@PathVariable Long id, @RequestBody @Valid DictItemDTO dto) {
        return Result.ok(dictService.update(id, dto));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        dictService.delete(id);
        return Result.ok();
    }
}
