package com.ems.repair.controller;

import com.ems.common.api.PageResult;
import com.ems.common.api.Result;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import com.ems.repair.dto.AssignDTO;
import com.ems.repair.dto.CancelDTO;
import com.ems.repair.dto.WorkOrderQuery;
import com.ems.repair.service.WorkOrderService;
import com.ems.repair.service.WorkOrderStateService;
import com.ems.repair.vo.WorkOrderActionVO;
import com.ems.repair.vo.WorkOrderDetailVO;
import com.ems.repair.vo.WorkOrderRowVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 工单接口（《03》6）。查询按数据范围，流转动作由角色 + 状态机双重校验。
 */
@RestController
@RequestMapping("/api/work-orders")
@RequiredArgsConstructor
public class WorkOrderController {

    private final WorkOrderService workOrderService;
    private final WorkOrderStateService stateService;

    @GetMapping
    public Result<PageResult<WorkOrderRowVO>> page(WorkOrderQuery query) {
        return Result.ok(workOrderService.page(query));
    }

    @GetMapping("/my")
    public Result<PageResult<WorkOrderRowVO>> my(WorkOrderQuery query) {
        return Result.ok(workOrderService.my(query));
    }

    @GetMapping("/{id}")
    public Result<WorkOrderDetailVO> detail(@PathVariable Long id) {
        return Result.ok(workOrderService.detail(id));
    }

    @PostMapping("/{id}/assign")
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<WorkOrderActionVO> assign(@PathVariable Long id, @RequestBody @Valid AssignDTO dto) {
        return Result.ok(workOrderService.toActionVO(stateService.assign(id, dto)));
    }

    @PostMapping("/{id}/reassign")
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<WorkOrderActionVO> reassign(@PathVariable Long id, @RequestBody @Valid AssignDTO dto) {
        return Result.ok(workOrderService.toActionVO(stateService.reassign(id, dto)));
    }

    @PostMapping("/{id}/accept")
    @RequireRole(Role.TECHNICIAN)
    public Result<WorkOrderActionVO> accept(@PathVariable Long id) {
        return Result.ok(workOrderService.toActionVO(stateService.accept(id)));
    }

    @PostMapping("/{id}/cancel")
    @RequireRole({Role.EQUIP_MANAGER, Role.OPERATOR})
    public Result<WorkOrderActionVO> cancel(@PathVariable Long id, @RequestBody @Valid CancelDTO dto) {
        return Result.ok(workOrderService.toActionVO(stateService.cancel(id, dto)));
    }
}
