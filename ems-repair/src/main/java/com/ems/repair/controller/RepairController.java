package com.ems.repair.controller;

import com.ems.common.api.PageResult;
import com.ems.common.api.Result;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import com.ems.repair.dto.CancelDTO;
import com.ems.repair.dto.RepairQuery;
import com.ems.repair.dto.RepairSubmitDTO;
import com.ems.repair.service.RepairService;
import com.ems.repair.vo.RepairRowVO;
import com.ems.repair.vo.RepairSubmitVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 报修单接口（《03》5.1）。提交仅生产人员（含主管），撤销限本人或设备管理员。
 */
@RestController
@RequestMapping("/api/repairs")
@RequiredArgsConstructor
public class RepairController {

    private final RepairService repairService;

    @PostMapping
    @RequireRole(Role.OPERATOR)
    public Result<RepairSubmitVO> submit(@RequestBody @Valid RepairSubmitDTO dto) {
        return Result.ok(repairService.submit(dto));
    }

    @GetMapping
    @RequireRole({Role.ADMIN, Role.EQUIP_MANAGER, Role.OPERATOR})
    public Result<PageResult<RepairRowVO>> page(RepairQuery query) {
        return Result.ok(repairService.page(query));
    }

    @GetMapping("/my")
    public Result<PageResult<RepairRowVO>> my(RepairQuery query) {
        return Result.ok(repairService.my(query));
    }

    @GetMapping("/{id}")
    public Result<RepairRowVO> detail(@PathVariable Long id) {
        return Result.ok(repairService.detail(id));
    }

    @PostMapping("/{id}/cancel")
    @RequireRole({Role.OPERATOR, Role.EQUIP_MANAGER})
    public Result<Void> cancel(@PathVariable Long id,
                               @RequestBody(required = false) CancelDTO dto) {
        repairService.cancel(id, dto);
        return Result.ok();
    }
}
