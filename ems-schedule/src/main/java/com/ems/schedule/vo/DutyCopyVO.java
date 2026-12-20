package com.ems.schedule.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 按周复制结果：{ inserted: 5, skipped: 2 }。
 */
@Data
@AllArgsConstructor
public class DutyCopyVO {

    private int inserted;
    private int skipped;
}
