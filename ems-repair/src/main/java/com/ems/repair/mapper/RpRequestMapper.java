package com.ems.repair.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ems.repair.entity.RpRequest;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface RpRequestMapper extends BaseMapper<RpRequest> {

    /** 当日最大报修单号（含已取消），用于 BX-yyyyMMdd-xxxx 递增。 */
    @Select("SELECT request_no FROM rp_request WHERE request_no LIKE CONCAT(#{prefix}, '%') ORDER BY request_no DESC LIMIT 1")
    String selectMaxNo(@Param("prefix") String prefix);
}
