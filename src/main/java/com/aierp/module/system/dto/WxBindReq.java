package com.aierp.module.system.dto;

import jakarta.validation.constraints.NotBlank;

public class WxBindReq {

    @NotBlank(message = "bindToken 不能为空")
    private String bindToken;

    @NotBlank(message = "username 不能为空")
    private String username;

    @NotBlank(message = "password 不能为空")
    private String password;

    private String nickname;
    private String avatarUrl;

    public String getBindToken() { return bindToken; }
    public void setBindToken(String bindToken) { this.bindToken = bindToken; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getNickname() { return nickname; }
    public void setNickname(String nickname) { this.nickname = nickname; }
    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
}
