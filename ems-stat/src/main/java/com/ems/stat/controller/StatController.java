package com.ems.stat.controller;

import com.ems.common.api.Result;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import com.ems.stat.dto.StatQuery;
import com.ems.stat.service.StatService;
import com.ems.stat.vo.FaultStatVO;
import com.ems.stat.vo.OverviewVO;
import com.ems.stat.vo.PartsStatVO;
import com.ems.stat.vo.WorkloadRowVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 统计报表接口（《03》§10）。
 * 权限：概览/故障/备件 = 设备管理员 + ADMIN；人员工作量额外放开技术员，但服务层强制只返回本人数据。
 */
@RestController
@RequestMapping("/api/stat")
@RequiredArgsConstructor
public class StatController {

    private final StatService statService;

    @GetMapping("/overview")
    @RequireRole({Role.EQUIP_MANAGER, Role.ADMIN})
    public Result<OverviewVO> overview() {
        return Result.ok(statService.overview());
    }

    @GetMapping("/fault")
    @RequireRole({Role.EQUIP_MANAGER, Role.ADMIN})
    public Result<FaultStatVO> fault(StatQuery query) {
        return Result.ok(statService.fault(query));
    }

    @GetMapping("/workload")
    @RequireRole({Role.EQUIP_MANAGER, Role.ADMIN, Role.TECHNICIAN})
    public Result<List<WorkloadRowVO>> workload(StatQuery query) {
        return Result.ok(statService.workload(query));
    }

    @GetMapping("/parts")
    @RequireRole({Role.EQUIP_MANAGER, Role.ADMIN})
    public Result<PartsStatVO> parts(StatQuery query) {
        return Result.ok(statService.parts(query));
    }
}
