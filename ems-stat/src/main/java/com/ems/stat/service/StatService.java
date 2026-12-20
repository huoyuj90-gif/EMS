package com.ems.stat.service;

import com.ems.stat.dto.StatQuery;
import com.ems.stat.vo.FaultStatVO;
import com.ems.stat.vo.OverviewVO;
import com.ems.stat.vo.PartsStatVO;
import com.ems.stat.vo.WorkloadRowVO;

import java.util.List;

/**
 * 统计报表服务（《03》§10）。所有指标口径见《开发文档》6.15，
 * 统计期按已关闭工单的 closed_at 落库时间过滤，除零一律返回 null（前端显示「—」）。
 */
public interface StatService {

    OverviewVO overview();

    FaultStatVO fault(StatQuery query);

    List<WorkloadRowVO> workload(StatQuery query);

    PartsStatVO parts(StatQuery query);
}
