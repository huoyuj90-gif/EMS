package com.ems.stat.vo;

import java.util.List;

/** 故障分析响应体：汇总卡 + 明细行。 */
public record FaultStatVO(FaultSummaryVO summary, List<FaultRowVO> rows) {
}
