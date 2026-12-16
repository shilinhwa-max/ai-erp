package com.aierp.module.system.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** POST /api/system/view-prefs/{tableKey}/views：另存为命名视图 */
@Data
public class ViewCreateReq {

    @NotBlank(message = "视图名不能为空")
    @Size(max = 30, message = "视图名最长 30 字")
    private String name;

    @NotNull(message = "config 不能为空")
    private JsonNode config;
}
