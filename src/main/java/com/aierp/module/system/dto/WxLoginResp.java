package com.aierp.module.system.dto;

import java.util.List;

public class WxLoginResp {

    /** BOUND / NEED_BIND / PENDING */
    private String status;
    private String bindToken;
    private String accessToken;
    private String refreshToken;
    private UserBrief user;
    private String message;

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

        public Long getId() { return id; }
        public String getUsername() { return username; }
        public String getRealName() { return realName; }
        public List<String> getRoles() { return roles; }
        public Integer getDataScope() { return dataScope; }
    }

    public static WxLoginResp bound(LoginResp login) {
        WxLoginResp r = new WxLoginResp();
        r.status = "BOUND";
        r.accessToken = login.getAccessToken();
        r.refreshToken = login.getRefreshToken();
        r.user = new UserBrief(login.getUser().getId(), login.getUser().getUsername(),
                login.getUser().getRealName(), login.getUser().getRoles(), login.getUser().getDataScope());
        return r;
    }

    public static WxLoginResp needBind(String bindToken) {
        WxLoginResp r = new WxLoginResp();
        r.status = "NEED_BIND";
        r.bindToken = bindToken;
        return r;
    }

    public static WxLoginResp pending(String message) {
        WxLoginResp r = new WxLoginResp();
        r.status = "PENDING";
        r.message = message;
        return r;
    }

    public String getStatus() { return status; }
    public String getBindToken() { return bindToken; }
    public String getAccessToken() { return accessToken; }
    public String getRefreshToken() { return refreshToken; }
    public UserBrief getUser() { return user; }
    public String getMessage() { return message; }
}
