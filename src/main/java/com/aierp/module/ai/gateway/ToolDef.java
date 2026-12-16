package com.aierp.module.ai.gateway;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ToolDef {

    private String name;
    private String description;
    private String parametersJsonSchema;
}
