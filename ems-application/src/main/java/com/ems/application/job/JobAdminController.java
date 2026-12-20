package com.ems.application.job;

import com.ems.common.api.Result;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 定时任务运维入口（仅 ADMIN）：便于验收与排障时立即执行一次巡检/汇总，逻辑与定时触发完全一致。
 * 补充报修超时巡检的手动入口在 {@code POST /api/supplements/timeout-notify}。
 */
@RestController
@RequestMapping("/api/admin/jobs")
@RequiredArgsConstructor
public class JobAdminController {

    private final EquipmentLockConsistencyJob lockConsistencyJob;
    private final ShortageSummaryJob shortageSummaryJob;

    @PostMapping("/lock-consistency")
    @RequireRole(Role.ADMIN)
    public Result<EquipmentLockConsistencyJob.LockCheckResult> lockConsistency() {
        return Result.ok(lockConsistencyJob.runCheck());
    }

    @PostMapping("/shortage-summary")
    @RequireRole(Role.ADMIN)
    public Result<ShortageSummaryJob.ShortageSummaryResult> shortageSummary() {
        return Result.ok(shortageSummaryJob.summaryYesterday());
    }
}
