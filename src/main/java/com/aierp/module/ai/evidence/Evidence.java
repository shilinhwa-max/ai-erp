package com.aierp.module.ai.evidence;

import com.aierp.module.ai.dsl.QueryResult;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 证据链（docs/05 §5）：所有 AI 返回必须附带。
 * 事实（表格数据）与推断（AI 解释）分开；预测类必须 confidence low/medium。
 */
@Getter
@Setter
public class Evidence {

    private List<QueryResult.SourceRef> sources;
    private String calc;
    private String confidence;
}
