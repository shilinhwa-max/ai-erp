package com.aierp.module.crm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
public class FollowSaveReq {

    @NotNull(message = "客户不能为空")
    private Long customerId;

    private Long oppId;

    private LocalDateTime followTime;

    /** call / visit / email / wechat / other */
    private String followType;

    @NotBlank(message = "跟进内容不能为空")
    @Size(max = 1000, message = "跟进内容过长")
    private String content;

    private String nextAction;

    private LocalDate nextDate;
}
