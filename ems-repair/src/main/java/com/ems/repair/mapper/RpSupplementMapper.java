package com.ems.repair.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ems.repair.entity.RpSupplement;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface RpSupplementMapper extends BaseMapper<RpSupplement> {

    @Select("SELECT supplement_no FROM rp_supplement WHERE supplement_no LIKE CONCAT(#{prefix}, '%') "
            + "ORDER BY supplement_no DESC LIMIT 1")
    String selectMaxNo(@Param("prefix") String prefix);
}
