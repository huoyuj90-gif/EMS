package com.ems.schedule.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ems.schedule.entity.SchDispatchCursor;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;

/**
 * 轮询游标（《04》第 2 节 SQL-2）。并发正确性依赖：
 * <ol>
 *   <li>当日首行用 INSERT IGNORE 保证幂等；</li>
 *   <li>读取用 SELECT ... FOR UPDATE 串行化同日自动派工；</li>
 *   <li>推进用 UPSERT，无论是否并列都更新。</li>
 * </ol>
 */
@Mapper
public interface SchDispatchCursorMapper extends BaseMapper<SchDispatchCursor> {

    @Insert("INSERT IGNORE INTO sch_dispatch_cursor (duty_date, last_technician_id) VALUES (#{dutyDate}, 0)")
    int insertIgnore(@Param("dutyDate") LocalDate dutyDate);

    @Select("SELECT last_technician_id FROM sch_dispatch_cursor WHERE duty_date = #{dutyDate} FOR UPDATE")
    Long selectForUpdate(@Param("dutyDate") LocalDate dutyDate);

    @Insert("""
            INSERT INTO sch_dispatch_cursor (duty_date, last_technician_id) VALUES (#{dutyDate}, #{technicianId})
            ON DUPLICATE KEY UPDATE last_technician_id = #{technicianId}
            """)
    int upsertLastTechnician(@Param("dutyDate") LocalDate dutyDate, @Param("technicianId") Long technicianId);
}
