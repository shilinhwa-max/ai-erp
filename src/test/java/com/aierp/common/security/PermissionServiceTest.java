package com.aierp.common.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C03 权限匹配与入口授权单元测试（流程文件 §5 步骤 2.1）。
 */
class PermissionServiceTest {

    private final PermissionService service = new PermissionService();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(String... perms) {
        List<SimpleGrantedAuthority> authorities = new java.util.ArrayList<>();
        for (String p : perms) {
            authorities.add(new SimpleGrantedAuthority(p));
        }
        Authentication auth = new UsernamePasswordAuthenticationToken("u", "n/a", authorities);
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    // ---- matches（纯静态规则） ----

    @Test
    void starMatchesEverything() {
        assertTrue(PermissionService.matches("*", "finance:approve"));
        assertTrue(PermissionService.matches("*", "anything"));
    }

    @Test
    void exactMatch() {
        assertTrue(PermissionService.matches("purchase:read", "purchase:read"));
        assertFalse(PermissionService.matches("purchase:read", "purchase:write"));
    }

    @Test
    void modulePrefixWildcard() {
        assertTrue(PermissionService.matches("purchase:*", "purchase:read"));
        assertTrue(PermissionService.matches("purchase:*", "purchase:approve"));
        assertFalse(PermissionService.matches("purchase:*", "sale:read"));
        assertFalse(PermissionService.matches("purchase:*", "purchaseread"));
    }

    @Test
    void roleAuthorityNeverMatchesPermCode() {
        assertFalse(PermissionService.matches("ROLE_ADMIN", "base:read"));
        assertFalse(PermissionService.matches("ROLE_OPERATOR", "ai:use"));
    }

    @Test
    void blankAndNullDenied() {
        assertFalse(PermissionService.matches(null, "base:read"));
        assertFalse(PermissionService.matches("", "base:read"));
        assertFalse(PermissionService.matches("base:read", null));
        assertFalse(PermissionService.matches("base:read", ""));
    }

    // ---- check（SecurityContext 集成） ----

    @Test
    void anonymousDenied() {
        Authentication anon = new AnonymousAuthenticationToken("k", "anon",
                List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS")));
        SecurityContextHolder.getContext().setAuthentication(anon);
        assertFalse(service.check("base:read"));
    }

    @Test
    void noContextDenied() {
        assertFalse(service.check("base:read"));
    }

    @Test
    void adminStarPassesAnyCheck() {
        authenticate("*");
        assertTrue(service.check("finance:approve"));
        assertTrue(service.check("ai:use"));
    }

    @Test
    void operatorGrantedPermPasses() {
        authenticate("purchase:*", "base:read", "ai:use");
        assertTrue(service.check("purchase:approve"));
        assertTrue(service.check("base:read"));
        assertTrue(service.check("ai:use"));
        assertFalse(service.check("finance:write"));
        assertFalse(service.check("sale:write"));
    }

    @Test
    void requiredMustBePresent() {
        authenticate("base:read");
        assertFalse(service.check(null));
        assertFalse(service.check(" "));
    }
}
