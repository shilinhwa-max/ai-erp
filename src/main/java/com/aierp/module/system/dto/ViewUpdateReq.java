package com.aierp.module.system.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** PUT /api/system/view-prefs/views/{id}：更新命名视图（name/config 均可选，至少一项） */
@Data
public class ViewUpdateReq {

    @Size(max = 30, message = "视图名最长 30 字")
    private String name;

    private JsonNode config;
}
