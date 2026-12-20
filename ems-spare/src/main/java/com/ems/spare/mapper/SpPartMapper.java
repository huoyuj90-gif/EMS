package com.ems.spare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ems.spare.entity.SpPart;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 备件台账。扣减与调整用带条件的单条 UPDATE 完成，把「校验库存」与「扣减」压成一次原子操作，
 * 避免先查后改的并发超卖（《开发文档》6.9 库存硬拦截）。
 */
public interface SpPartMapper extends BaseMapper<SpPart> {

    /** 当日/历史最大编号（含逻辑删除行，防止编号复用）。 */
    @Select("SELECT MAX(part_no) FROM sp_part WHERE part_no LIKE CONCAT(#{prefix}, '%')")
    String selectMaxNo(@Param("prefix") String prefix);

    @Update("UPDATE sp_part SET stock_qty = stock_qty - #{qty}, updated_at = NOW() "
            + "WHERE id = #{id} AND deleted = 0 AND stock_qty >= #{qty}")
    int deduct(@Param("id") Long id, @Param("qty") int qty);

    @Update("UPDATE sp_part SET stock_qty = stock_qty + #{delta}, updated_at = NOW() "
            + "WHERE id = #{id} AND deleted = 0 AND stock_qty + #{delta} >= 0")
    int adjust(@Param("id") Long id, @Param("delta") int delta);

    @Select("SELECT stock_qty FROM sp_part WHERE id = #{id} AND deleted = 0")
    Integer selectStock(@Param("id") Long id);
}
