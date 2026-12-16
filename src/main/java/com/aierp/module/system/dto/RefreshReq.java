package com.aierp.module.system.dto;

import jakarta.validation.constraints.NotBlank;

public class RefreshReq {

    @NotBlank(message = "refreshToken 不能为空")
    private String refreshToken;

    public String getRefreshToken() {
        return refreshToken;
    }

    public void setRefreshToken(String refreshToken) {
        this.refreshToken = refreshToken;
    }
}
