package com.ems.common.no;

import com.ems.common.api.ErrorCode;
import com.ems.common.exception.BizException;
import org.springframework.dao.DuplicateKeyException;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 业务编号生成：<业务前缀>-<yyyyMMdd>-<4 位当日序号>，如 BX-20261220-0001。
 * <p>
 * 实现依据《01 系统架构设计》3.5：当日最大号无行可锁，因此采用「查最大号 + 唯一索引兜底 + 冲突重试」，
 * 最多重试 3 次。调用方负责把 no 落库并在唯一键冲突时抛出 {@link DuplicateKeyException}。
 */
public class NoGenerator {

    public static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final int MAX_ATTEMPTS = 3;

    /**
     * @param bizPrefix 业务前缀，如 BX / GD / PM
     * @param date      业务日期，决定编号中的 yyyyMMdd
     * @param maxNoLookup 入参为编号前缀（如 BX-20261220-），返回库中当日最大编号，可为 null
     * @param persist     入参为完整编号，负责落库；唯一键冲突时须抛 DuplicateKeyException
     * @return 最终成功落库的编号
     */
    public String generate(String bizPrefix, LocalDate date,
                           Function<String, String> maxNoLookup, Consumer<String> persist) {
        String prefix = prefixOf(bizPrefix, date);
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String maxNo = maxNoLookup.apply(prefix);
            int nextSeq = parseSequence(prefix, maxNo) + 1;
            String candidate = prefix + pad(nextSeq);
            try {
                persist.accept(candidate);
                return candidate;
            } catch (DuplicateKeyException ex) {
                // 并发下被别的请求抢先占用，重试
            }
        }
        throw new BizException(ErrorCode.CONFLICT, "编号生成冲突，请重试");
    }

    public String prefixOf(String bizPrefix, LocalDate date) {
        return bizPrefix + "-" + DATE_FORMAT.format(date) + "-";
    }

    private int parseSequence(String prefix, String maxNo) {
        if (maxNo == null || maxNo.isBlank()) {
            return 0;
        }
        String tail = maxNo.startsWith(prefix) ? maxNo.substring(prefix.length()) : maxNo;
        try {
            return Integer.parseInt(tail);
        } catch (NumberFormatException ex) {
            throw new IllegalStateException("已有编号格式非法：" + maxNo, ex);
        }
    }

    private String pad(int seq) {
        return String.format("%04d", seq);
    }
}
