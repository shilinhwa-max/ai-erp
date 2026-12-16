package com.aierp.module.system.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** PUT /api/system/view-prefs/{tableKey}：保存个人默认视图配置 */
@Data
public class ViewPrefSaveReq {

    @NotNull(message = "config 不能为空")
    private JsonNode config;
}
