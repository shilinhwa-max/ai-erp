package com.aierp.common.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class CurrentUser {

    private CurrentUser() {
    }

    public static AuthUser get() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthUser user) {
            return user;
        }
        return null;
    }

    public static Long id() {
        AuthUser user = get();
        return user == null ? null : user.id();
    }

    public static String username() {
        AuthUser user = get();
        return user == null ? null : user.username();
    }
}
