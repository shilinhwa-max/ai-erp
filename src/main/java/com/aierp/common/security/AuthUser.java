package com.aierp.common.security;

import java.util.List;

/**
 * 登录用户主体，存入 SecurityContext
 */
public record AuthUser(Long id, String username, List<String> roles) {
}
