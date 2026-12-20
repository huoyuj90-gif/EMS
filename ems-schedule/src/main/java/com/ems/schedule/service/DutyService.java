package com.ems.schedule.service;

import com.ems.schedule.dto.DutyCopyDTO;
import com.ems.schedule.dto.DutyCreateDTO;
import com.ems.schedule.vo.DutyCopyVO;
import com.ems.schedule.vo.DutyVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 值班排班（《03》7）。过去日期只读；同日同人唯一由数据库唯一键兜底。
 */
public interface DutyService {

    /** 日期区间排班（含技术员姓名）。 */
    List<DutyVO> range(LocalDate startDate, LocalDate endDate);

    /** 今日值班技术员。 */
    List<DutyVO> today();

    /** 批量新增：技术员必须为启用 TECHNICIAN；同日重复整体失败。 */
    List<DutyVO> create(DutyCreateDTO dto);

    /** 删除单条；过去日期只读。 */
    void delete(Long id);

    /** 按周复制，返回 inserted / skipped。 */
    DutyCopyVO copy(DutyCopyDTO dto);

    /** 某日启用状态的值班技术员 ID（升序），供自动派工使用。 */
    List<Long> enabledTechnicianIds(LocalDate date);
}
