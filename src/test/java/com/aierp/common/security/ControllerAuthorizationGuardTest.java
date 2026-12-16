package com.aierp.common.security;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * C03 反射守卫：所有 Controller 的 HTTP 映射方法必须声明 {@link PreAuthorize}
 * （方法级或类级），防止新增入口漏挂授权（R-06 / 流程文件 §5 步骤 2.1）。
 *
 * 明确豁免（低风险，仅登录/绑定/健康类入口，另有 SecurityConfig 过滤链保护）：
 * - AuthController.login / refresh / change-password
 * - WxController.login / bind
 * - OrgController.tree（只读组织树，供登录后下拉使用）
 * - HealthController.health / me（健康检查与当前登录态）
 * - WeComController.callback / verify（企业微信回调，官方签名校验即鉴权，SecurityConfig permitAll）
 */
class ControllerAuthorizationGuardTest {

    private static final Set<String> ALLOWLIST = Set.of(
            "AuthController.login",
            "AuthController.refresh",
            "AuthController.changePassword",
            "AuthController.logout",
            "WxController.login",
            "WxController.bind",
            "OrgController.tree",
            "HealthController.health",
            "HealthController.me",
            "WeComController.callback",
            "WeComController.verify"
    );

    private static final List<Class<?>> MAPPINGS = List.of(
            GetMapping.class, PostMapping.class, PutMapping.class,
            DeleteMapping.class, PatchMapping.class, RequestMapping.class);

    @Test
    void everyMappedHandlerHasPreAuthorize() throws Exception {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));

        List<String> missing = new ArrayList<>();
        int scanned = 0;
        for (var bd : scanner.findCandidateComponents("com.aierp")) {
            Class<?> cls = Class.forName(bd.getBeanClassName());
            scanned++;
            PreAuthorize classAnn = cls.getAnnotation(PreAuthorize.class);
            for (Method m : cls.getDeclaredMethods()) {
                if (!isMapped(m)) {
                    continue;
                }
                if (ALLOWLIST.contains(cls.getSimpleName() + "." + m.getName())) {
                    continue;
                }
                if (classAnn == null && m.getAnnotation(PreAuthorize.class) == null) {
                    missing.add(cls.getSimpleName() + "." + m.getName());
                }
            }
        }

        assertTrue(scanned > 10, "controller 扫描数量异常: " + scanned);
        if (!missing.isEmpty()) {
            fail("以下入口缺少 @PreAuthorize（类级或方法级）: " + String.join(", ", missing));
        }
    }

    @Test
    void allowlistEntriesStillExist() throws Exception {
        // 豁免清单不能腐化：条目必须对应真实存在的映射方法
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        java.util.Set<String> actual = new java.util.HashSet<>();
        for (var bd : scanner.findCandidateComponents("com.aierp")) {
            Class<?> cls = Class.forName(bd.getBeanClassName());
            for (Method m : cls.getDeclaredMethods()) {
                if (isMapped(m)) {
                    actual.add(cls.getSimpleName() + "." + m.getName());
                }
            }
        }
        List<String> stale = ALLOWLIST.stream().filter(a -> !actual.contains(a)).toList();
        assertTrue(stale.isEmpty(), "豁免清单已过期（方法不存在）: " + stale);
    }

    private boolean isMapped(Method m) {
        return m.getAnnotation(GetMapping.class) != null
                || m.getAnnotation(PostMapping.class) != null
                || m.getAnnotation(PutMapping.class) != null
                || m.getAnnotation(DeleteMapping.class) != null
                || m.getAnnotation(PatchMapping.class) != null
                || m.getAnnotation(RequestMapping.class) != null;
    }
}
