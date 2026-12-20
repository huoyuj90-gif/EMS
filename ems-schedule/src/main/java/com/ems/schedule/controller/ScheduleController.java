package com.ems.schedule.controller;

import com.ems.common.api.Result;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import com.ems.schedule.dto.DutyCopyDTO;
import com.ems.schedule.dto.DutyCreateDTO;
import com.ems.schedule.service.DutyService;
import com.ems.schedule.vo.DutyCopyVO;
import com.ems.schedule.vo.DutyVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 值班排班接口（《03》7）。查询公开，维护仅设备管理员。
 */
@RestController
@RequestMapping("/api/schedules")
@RequiredArgsConstructor
public class ScheduleController {

    private final DutyService dutyService;

    @GetMapping
    public Result<List<DutyVO>> range(
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate startDate,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate endDate) {
        return Result.ok(dutyService.range(startDate, endDate));
    }

    @GetMapping("/today")
    public Result<List<DutyVO>> today() {
        return Result.ok(dutyService.today());
    }

    @PostMapping
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<List<DutyVO>> create(@RequestBody @Valid DutyCreateDTO dto) {
        return Result.ok(dutyService.create(dto));
    }

    @DeleteMapping("/{id}")
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<Void> delete(@PathVariable Long id) {
        dutyService.delete(id);
        return Result.ok();
    }

    @PostMapping("/copy")
    @RequireRole(Role.EQUIP_MANAGER)
    public Result<DutyCopyVO> copy(@RequestBody @Valid DutyCopyDTO dto) {
        return Result.ok(dutyService.copy(dto));
    }
}
