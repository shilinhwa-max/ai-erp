package com.aierp.module.ai.dsl;

import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.Map;

/**
 * 查询计划 DSL：AI 不拼 SQL，只产出受约束 JSON，后端白名单校验后参数化执行。
 */
@Getter
@Setter
public class QueryPlan {

    /**
     * 数据源：purchase(采购订单) / sales(销售订单) / delivery(销售出库) / stock(现存量)。
     * order_amount 等跨域指标必须显式指定；stock_qty 默认 stock，sales_amount 等默认 delivery。
     */
    private String source;
    private List<String> metrics;
    private List<String> dimensions;
    private Map<String, Object> filters;
    private OrderBy orderBy;
    private Integer limit;

    @Getter
    @Setter
    public static class OrderBy {
        private String metric;
        private Boolean desc;
    }

    public static class DateRange {
        private String from;
        private String to;

        public String getFrom() { return from; }
        public void setFrom(String from) { this.from = from; }
        public String getTo() { return to; }
        public void setTo(String to) { this.to = to; }
    }
}
