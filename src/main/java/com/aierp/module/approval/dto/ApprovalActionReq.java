package com.aierp.module.approval.dto;

public record ApprovalActionReq(
        String action,
        String comment,
        Long transferTo
) {
}
