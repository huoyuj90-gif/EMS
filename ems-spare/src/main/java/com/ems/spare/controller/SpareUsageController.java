package com.ems.spare.controller;

import com.ems.common.api.PageResult;
import com.ems.common.api.Result;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import com.ems.spare.dto.UsageCreateDTO;
import com.ems.spare.dto.UsageQuery;
import com.ems.spare.service.SpareUsageService;
import com.ems.spare.vo.UsageVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 备件领用接口（《03》8）。领用仅技术员本人；列表按数据范围（技术员只看自己）。
 */
@RestController
@RequestMapping("/api/spare-usages")
@RequiredArgsConstructor
public class SpareUsageController {

    private final SpareUsageService usageService;

    @PostMapping
    @RequireRole(Role.TECHNICIAN)
    public Result<UsageVO> create(@RequestBody @Valid UsageCreateDTO dto) {
        return Result.ok(usageService.create(dto));
    }

    @GetMapping
    public Result<PageResult<UsageVO>> page(UsageQuery query) {
        return Result.ok(usageService.page(query));
    }
}
