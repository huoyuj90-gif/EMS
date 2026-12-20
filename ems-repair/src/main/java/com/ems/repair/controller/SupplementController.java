package com.ems.repair.controller;

import com.ems.common.api.PageResult;
import com.ems.common.api.Result;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import com.ems.repair.dto.RejectDTO;
import com.ems.repair.dto.SupplementCreateDTO;
import com.ems.repair.dto.SupplementQuery;
import com.ems.repair.job.SupplementTimeoutJob;
import com.ems.repair.service.SupplementService;
import com.ems.repair.vo.SupplementVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 补充报修接口（《03》5.2）。同意/拒绝的身份与状态校验全部在服务层（含代行与自审拦截）。
 */
@RestController
@RequestMapping("/api/supplements")
@RequiredArgsConstructor
public class SupplementController {

    private final SupplementService supplementService;
    private final SupplementTimeoutJob supplementTimeoutJob;

    @PostMapping
    public Result<SupplementVO> create(@RequestBody @Valid SupplementCreateDTO dto) {
        return Result.ok(supplementService.create(dto));
    }

    @GetMapping
    public Result<PageResult<SupplementVO>> page(SupplementQuery query) {
        return Result.ok(supplementService.page(query));
    }

    @GetMapping("/pending")
    public Result<List<SupplementVO>> pending() {
        return Result.ok(supplementService.pending());
    }

    /**
     * 运维入口：立即执行「补充报修超 4 小时」超时巡检（定时任务每 30 分钟自动执行一次）。
     * 返回本次发出提醒的补充报修单数。
     */
    @PostMapping("/timeout-notify")
    @RequireRole(Role.ADMIN)
    public Result<Integer> timeoutNotify() {
        return Result.ok(supplementTimeoutJob.notifyOverdue());
    }

    @GetMapping("/{id}")
    public Result<SupplementVO> detail(@PathVariable Long id) {
        return Result.ok(supplementService.detail(id));
    }

    @PostMapping("/{id}/approve")
    public Result<SupplementVO> approve(@PathVariable Long id) {
        return Result.ok(supplementService.approve(id));
    }

    @PostMapping("/{id}/reject")
    public Result<SupplementVO> reject(@PathVariable Long id, @RequestBody @Valid RejectDTO dto) {
        return Result.ok(supplementService.reject(id, dto.getReason()));
    }

    @PostMapping("/{id}/withdraw")
    public Result<SupplementVO> withdraw(@PathVariable Long id) {
        return Result.ok(supplementService.withdraw(id));
    }
}
