package com.ems.repair.controller;

import com.ems.common.api.PageResult;
import com.ems.common.api.Result;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import com.ems.repair.dto.AssignDTO;
import com.ems.repair.dto.CancelDTO;
import com.ems.repair.dto.CompleteDTO;
import com.ems.repair.dto.PriorityDTO;
import com.ems.repair.dto.RejectDTO;
import com.ems.repair.dto.ShortageDTO;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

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

    @PostMapping("/{id}/complete")
    @RequireRole(Role.TECHNICIAN)
    public Result<WorkOrderActionVO> complete(@PathVariable Long id, @RequestBody @Valid CompleteDTO dto) {
        return Result.ok(workOrderService.toActionVO(stateService.complete(id, dto)));
    }

    @PostMapping("/{id}/confirm")
    @RequireRole({Role.OPERATOR, Role.EQUIP_MANAGER})
    public Result<WorkOrderActionVO> confirm(@PathVariable Long id,
                                             @RequestBody(required = false) Map<String, String> body) {
        String remark = body == null ? null : body.get("remark");
        return Result.ok(workOrderService.toActionVO(stateService.confirm(id, remark)));
    }

    @PostMapping("/{id}/reject")
    @RequireRole({Role.OPERATOR, Role.EQUIP_MANAGER})
    public Result<WorkOrderActionVO> reject(@PathVariable Long id, @RequestBody @Valid RejectDTO dto) {
        return Result.ok(workOrderService.toActionVO(stateService.reject(id, dto.getReason())));
    }

    @PostMapping("/{id}/shortage")
    @RequireRole(Role.TECHNICIAN)
    public Result<WorkOrderActionVO> shortage(@PathVariable Long id, @RequestBody @Valid ShortageDTO dto) {
        return Result.ok(workOrderService.toActionVO(stateService.shortage(id, dto)));
    }

    @PutMapping("/{id}/priority")
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<WorkOrderActionVO> priority(@PathVariable Long id, @RequestBody @Valid PriorityDTO dto) {
        return Result.ok(workOrderService.toActionVO(stateService.updatePriority(id, dto)));
    }

    @PostMapping("/{id}/cancel")
    @RequireRole({Role.EQUIP_MANAGER, Role.OPERATOR})
    public Result<WorkOrderActionVO> cancel(@PathVariable Long id, @RequestBody @Valid CancelDTO dto) {
        return Result.ok(workOrderService.toActionVO(stateService.cancel(id, dto)));
    }
}
