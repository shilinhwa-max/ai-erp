package com.aierp.common.doc;

import com.aierp.common.exception.BizException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * 单据号生成：前缀-YYYYMMDD-4位流水，基于 sys_seq 表自增（单实例 synchronized + 行锁）
 */
@Component
public class DocNoGenerator {

    private final JdbcTemplate jdbcTemplate;

    public DocNoGenerator(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public synchronized String next(String prefix) {
        String date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String seqName = prefix + ":" + date;
        jdbcTemplate.update("INSERT INTO sys_seq(seq_name, next_val) VALUES (?, 1) " +
                "ON DUPLICATE KEY UPDATE next_val = next_val", seqName);
        jdbcTemplate.update("UPDATE sys_seq SET next_val = next_val + 1 WHERE seq_name = ?", seqName);
        Integer val = jdbcTemplate.queryForObject(
                "SELECT next_val FROM sys_seq WHERE seq_name = ?", Integer.class, seqName);
        if (val == null) {
            throw new BizException(500, "单据号生成失败");
        }
        return prefix + "-" + date + "-" + String.format("%04d", val - 1);
    }
}
