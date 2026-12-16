package com.aierp.module.approval.dto;

import java.util.List;

public record ProcessSaveReq(
        String code,
        String name,
        String moduleCode,
        List<StepDef> steps
) {
    public record StepDef(
            Integer stepNo,
            String name,
            String approverType,
            String approverRole,
            Long approverId,
            String nodeType
    ) {
    }
}
