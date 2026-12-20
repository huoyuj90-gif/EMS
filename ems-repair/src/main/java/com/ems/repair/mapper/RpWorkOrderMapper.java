package com.ems.repair.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ems.repair.entity.RpWorkOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface RpWorkOrderMapper extends BaseMapper<RpWorkOrder> {

    @Select("SELECT order_no FROM rp_work_order WHERE order_no LIKE CONCAT(#{prefix}, '%') ORDER BY order_no DESC LIMIT 1")
    String selectMaxNo(@Param("prefix") String prefix);

    /** 设备当前活动工单（四态之一），无则 null。 */
    @Select("""
            SELECT * FROM rp_work_order
            WHERE equipment_id = #{equipmentId}
              AND status IN ('PENDING','ASSIGNED','IN_PROGRESS','WAITING_CONFIRM')
            ORDER BY id DESC LIMIT 1
            """)
    RpWorkOrder selectActiveByEquipment(@Param("equipmentId") Long equipmentId);

    /** 在手工单量：仅 ASSIGNED + IN_PROGRESS 计入（《04》2 节 SQL-1，WAITING_CONFIRM 不计）。 */
    @Select("""
            <script>
            SELECT assignee_id AS assigneeId, COUNT(*) AS cnt
            FROM rp_work_order
            WHERE status IN ('ASSIGNED','IN_PROGRESS')
              AND assignee_id IN
              <foreach collection="assigneeIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            GROUP BY assignee_id
            </script>
            """)
    List<AssigneeLoad> countInHandByAssignees(@Param("assigneeIds") List<Long> assigneeIds);
}
