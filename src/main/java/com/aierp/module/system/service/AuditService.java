package com.aierp.module.system.service;

import com.aierp.common.security.CurrentUser;
import com.aierp.module.system.entity.SysAuditLog;
import com.aierp.module.system.mapper.SysAuditLogMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 审计日志：登录/审核/删除/导出/AI生成 等敏感操作必须记录
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final SysAuditLogMapper auditLogMapper;
    private final ObjectMapper objectMapper;

    public AuditService(SysAuditLogMapper auditLogMapper, ObjectMapper objectMapper) {
        this.auditLogMapper = auditLogMapper;
        this.objectMapper = objectMapper;
    }

    public void record(String module, String action, String targetType, Object targetId, Object detail) {
        try {
            SysAuditLog entry = new SysAuditLog();
            entry.setUserId(CurrentUser.id());
            entry.setUsername(CurrentUser.username());
            entry.setModule(module);
            entry.setAction(action);
            entry.setTargetType(targetType);
            entry.setTargetId(targetId == null ? null : String.valueOf(targetId));
            entry.setDetail(toJson(detail));
            entry.setIp(currentIp());
            auditLogMapper.insert(entry);
        } catch (Exception e) {
            // 审计失败不影响主流程，但要告警
            log.error("审计日志写入失败 module={} action={}", module, action, e);
        }
    }

    private String toJson(Object detail) {
        if (detail == null) {
            return null;
        }
        if (detail instanceof String s) {
            return s;
        }
        try {
            return objectMapper.writeValueAsString(detail);
        } catch (JsonProcessingException e) {
            return String.valueOf(detail);
        }
    }

    private String currentIp() {
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs != null) {
                // Forwarded headers are only trustworthy after a configured proxy has
                // stripped client-supplied values and supplied its own.
                HttpServletRequest request = attrs.getRequest();
                return request.getRemoteAddr();
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
