package com.aierp.module.system.controller;

import com.aierp.common.exception.BizException;
import com.aierp.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 账套与备份运维（V30）：库表数量 / 占用空间 / Flyway 版本。
 * 只读统计，不触碰业务数据。
 */
@Tag(name = "账套运维")
@RestController
@RequestMapping("/api/system/ops")
public class OpsController {

    private final DataSource dataSource;

    public OpsController(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @GetMapping("/stats")
    @PreAuthorize("@authz.check('system:read')")
    public ApiResponse<Map<String, Object>> stats() {
        Map<String, Object> out = new LinkedHashMap<>();
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            try (ResultSet rs = st.executeQuery(
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()")) {
                if (rs.next()) out.put("tableCount", rs.getInt(1));
            }
            try (ResultSet rs = st.executeQuery(
                    "SELECT ROUND(SUM(data_length + index_length) / 1024 / 1024, 1) FROM information_schema.tables "
                            + "WHERE table_schema = DATABASE()")) {
                if (rs.next()) out.put("sizeMb", rs.getBigDecimal(1));
            }
            try (ResultSet rs = st.executeQuery(
                    "SELECT version FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 1")) {
                if (rs.next()) out.put("flywayVersion", rs.getString(1));
            }
            try (ResultSet rs = st.executeQuery("SELECT DATABASE()")) {
                if (rs.next()) out.put("schema", rs.getString(1));
            }
        } catch (SQLException e) {
            throw new BizException("读取库信息失败：" + e.getMessage());
        }
        out.put("backupScript", "scripts/backup.ps1");
        out.put("restoreScript", "scripts/restore-drill.ps1");
        return ApiResponse.ok(out);
    }
}
