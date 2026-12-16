package com.aierp.common.security;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * C03 统一授权入口（流程文件 §5 步骤 2.1）。
 *
 * Controller 使用：{@code @PreAuthorize("@authz.check('purchase:approve')")}。
 * 权限来源与普通 API 完全一致（JWT perms claim → authorities），
 * AI 工具不设任何宽松通道——工具在会话内执行，受同一入口授权与数据域约束。
 */
@Component("authz")
public class PermissionService {

    /**
     * 当前认证是否拥有指定权限。
     * 匿名、未认证一律拒绝（由 Security 入口点转为 401/403）。
     */
    public boolean check(String required) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return false;
        }
        if (required == null || required.isBlank()) {
            return false;
        }
        for (GrantedAuthority ga : auth.getAuthorities()) {
            if (matches(ga.getAuthority(), required)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 匹配规则（静态可测）：
     * - {@code *} → 全部通过（ADMIN 超级权限）
     * - 精确相等 → 通过
     * - 以 {@code *} 结尾（如 {@code purchase:*}）→ 前缀匹配（如 purchase:read）
     * - 其余（含 ROLE_ 前缀角色）不匹配权限码
     */
    public static boolean matches(String granted, String required) {
        if (granted == null || granted.isBlank()) {
            return false;
        }
        if ("*".equals(granted) || granted.equals(required)) {
            return true;
        }
        if (granted.endsWith("*")) {
            String prefix = granted.substring(0, granted.length() - 1);
            return !prefix.isEmpty() && required.startsWith(prefix);
        }
        return false;
    }
}
