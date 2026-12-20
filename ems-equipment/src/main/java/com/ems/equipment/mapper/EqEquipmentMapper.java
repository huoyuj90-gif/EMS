package com.ems.equipment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ems.equipment.entity.EqEquipment;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface EqEquipmentMapper extends BaseMapper<EqEquipment> {

    /** 取某分类前缀下当日最大编码，用于 EQ-{分类码}-{4 位} 递增（唯一索引兜底冲突重试）。 */
    @Select("SELECT code FROM eq_equipment WHERE code LIKE CONCAT(#{prefix}, '%') ORDER BY code DESC LIMIT 1")
    String selectMaxCode(@Param("prefix") String prefix);
}
