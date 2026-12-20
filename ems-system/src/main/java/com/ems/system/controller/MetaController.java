package com.ems.system.controller;

import com.ems.common.api.OptionVO;
import com.ems.common.api.Result;
import com.ems.system.service.MetaService;
import com.ems.system.vo.DictItemVO;
import com.ems.system.vo.MetaUserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 元数据接口（《03》2）：登录即可访问，不含敏感信息。
 */
@RestController
@RequestMapping("/api/meta")
@RequiredArgsConstructor
public class MetaController {

    private final MetaService metaService;

    @GetMapping("/enums")
    public Result<Map<String, List<OptionVO>>> enums() {
        return Result.ok(metaService.enums());
    }

    @GetMapping("/dicts")
    public Result<List<DictItemVO>> dicts(@RequestParam(required = false) String typeCode) {
        return Result.ok(metaService.dicts(typeCode));
    }

    @GetMapping("/technicians")
    public Result<List<MetaUserVO>> technicians() {
        return Result.ok(metaService.technicians());
    }

    @GetMapping("/supervisors")
    public Result<List<MetaUserVO>> supervisors(@RequestParam(required = false) Long deptId) {
        return Result.ok(metaService.supervisors(deptId));
    }
}
