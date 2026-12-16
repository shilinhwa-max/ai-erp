package com.aierp.module.approval.dto;

public record StartApprovalReq(
        String bizType,
        Long bizId,
        String processCode
) {
}
