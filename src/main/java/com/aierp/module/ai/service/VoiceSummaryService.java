package com.aierp.module.ai.service;

import com.aierp.module.system.service.DashboardService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

/**
 * 经营日报口播文案：纯规则聚合，不依赖 LLM，供小程序 TTS 播报。
 */
@Service
public class VoiceSummaryService {

    private final DashboardService dashboardService;

    public VoiceSummaryService(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    public String dailySummary() {
        Map<String, Object> s = dashboardService.summary();
        List<Map<String, Object>> rank = dashboardService.customerRank();
        StringBuilder sb = new StringBuilder();
        sb.append("经营日报。");
        sb.append("今日销售额").append(money(s.get("todaySales"))).append("元，");
        sb.append("本月销售额").append(money(s.get("monthSales"))).append("元，");
        sb.append("本月采购额").append(money(s.get("monthPurchase"))).append("元。");
        sb.append("当前库存金额").append(money(s.get("inventoryValue"))).append("元。");
        sb.append("未清应收").append(money(s.get("openArAmount"))).append("元");
        long overdueCount = toLong(s.get("overdueArCount"));
        if (overdueCount > 0) {
            sb.append("，其中超期").append(overdueCount).append("笔，共")
                    .append(money(s.get("overdueArAmount"))).append("元，请尽快跟进催收。");
        } else {
            sb.append("，暂无超期。");
        }
        sb.append("未清应付").append(money(s.get("openApAmount"))).append("元。");
        long lowStock = toLong(s.get("lowStockCount"));
        if (lowStock > 0) {
            sb.append("另有").append(lowStock).append("项物料低于安全库存，建议补货。");
        }
        if (!rank.isEmpty()) {
            Map<String, Object> top = rank.get(0);
            Object name = top.get("name");
            sb.append("近九十天销售冠军为").append(name == null ? "未知客户" : name)
                    .append("，金额").append(money(top.get("amount"))).append("元。");
        }
        return sb.toString();
    }

    private String money(Object v) {
        BigDecimal d = v instanceof BigDecimal b ? b : new BigDecimal(String.valueOf(v == null ? 0 : v));
        return d.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private long toLong(Object v) {
        return v instanceof Number n ? n.longValue() : 0L;
    }
}
