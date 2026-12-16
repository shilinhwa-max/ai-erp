package com.aierp.module.system.dto;

import jakarta.validation.constraints.NotNull;

public class WxBindApproveReq {

    @NotNull(message = "id 不能为空")
    private Long id;

    /** true=通过 false=拒绝 */
    @NotNull(message = "pass 不能为空")
    private Boolean pass;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Boolean getPass() { return pass; }
    public void setPass(Boolean pass) { this.pass = pass; }
}
