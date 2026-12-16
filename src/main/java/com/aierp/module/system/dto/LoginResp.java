package com.aierp.module.system.dto;

import java.util.List;

public class LoginResp {

    private String accessToken;
    private String refreshToken;
    private UserBrief user;
    /** true=首次登录，必须先调用 /api/auth/change-password */
    private Boolean mustChangePassword;

    public LoginResp() {
    }

    public LoginResp(String accessToken, String refreshToken, UserBrief user) {
        this(accessToken, refreshToken, user, false);
    }

    public LoginResp(String accessToken, String refreshToken, UserBrief user, boolean mustChangePassword) {
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.user = user;
        this.mustChangePassword = mustChangePassword;
    }

    public Boolean getMustChangePassword() {
        return mustChangePassword;
    }

    public void setMustChangePassword(Boolean mustChangePassword) {
        this.mustChangePassword = mustChangePassword;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public void setAccessToken(String accessToken) {
        this.accessToken = accessToken;
    }

    public String getRefreshToken() {
        return refreshToken;
    }

    public void setRefreshToken(String refreshToken) {
        this.refreshToken = refreshToken;
    }

    public UserBrief getUser() {
        return user;
    }

    public void setUser(UserBrief user) {
        this.user = user;
    }

    public static class UserBrief {
        private Long id;
        private String username;
        private String realName;
        private List<String> roles;
        private Integer dataScope;

        public UserBrief(Long id, String username, String realName, List<String> roles, Integer dataScope) {
            this.id = id;
            this.username = username;
            this.realName = realName;
            this.roles = roles;
            this.dataScope = dataScope;
        }

        public Long getId() {
            return id;
        }

        public String getUsername() {
            return username;
        }

        public String getRealName() {
            return realName;
        }

        public List<String> getRoles() {
            return roles;
        }

        public Integer getDataScope() {
            return dataScope;
        }
    }
}
