package com.aierp.module.system.dto;

import jakarta.validation.Valid;
import lombok.Data;

import java.util.List;

/** 模块字段批量保存请求（整体覆盖：以本次提交的清单为准） */
@Data
public class ModuleFieldsSaveReq {

    @Valid
    private List<ModuleFieldReq> fields;
}
