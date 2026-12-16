package com.aierp.module.ai.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.ai.entity.AiSuggestionEntity;
import com.aierp.module.ai.mapper.AiSuggestionMapper;
import com.aierp.module.finance.service.GlService;
import com.aierp.module.inventory.entity.InvMovementEntity;
import com.aierp.module.inventory.entity.InvStockEntity;
import com.aierp.module.inventory.mapper.InvMovementMapper;
import com.aierp.module.inventory.mapper.InvStockMapper;
import com.aierp.module.inventory.service.InventoryService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 贾维斯主动建议引擎（V18 / Phase D1）。
 * 确定性规则扫描（非模型预测），每日去重（dedup_key=type:日期）：
 *   1) stock_alert    安全库存预警（复用 InventoryService.alerts）
 *   2) delivery_risk  交付风险（复用 DeliveryRiskService 口径：缺料/逾期/临期）
 *   3) ar_overdue     应收超期（复用 GlService.aging receivable 的逾期桶）
 *   4) ap_due         应付近 7 日到期 + 已逾期
 *   5) slow_moving    呆滞库存（有存量且连续 90 天无出库）
 * LLM 仅作可选润色（当前未配置密钥时保持模板文案，不影响生成）。
 */
@Service
public class SuggestionService {

    private static final Logger log = LoggerFactory.getLogger(SuggestionService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int SLOW_MOVING_DAYS = 90;
    private static final int AP_UPCOMING_DAYS = 7;

    private final AiSuggestionMapper suggestionMapper;
    private final InventoryService inventoryService;
    private final DeliveryRiskService deliveryRiskService;
    private final GlService glService;
    private final InvStockMapper stockMapper;
    private final InvMovementMapper movementMapper;

    public SuggestionService(AiSuggestionMapper suggestionMapper, InventoryService inventoryService,
                             DeliveryRiskService deliveryRiskService, GlService glService,
                             InvStockMapper stockMapper, InvMovementMapper movementMapper) {
        this.suggestionMapper = suggestionMapper;
        this.inventoryService = inventoryService;
        this.deliveryRiskService = deliveryRiskService;
        this.glService = glService;
        this.stockMapper = stockMapper;
        this.movementMapper = movementMapper;
    }

    /** 扫描全部规则并按日去重入库，返回统计。 */
    public Map<String, Object> scan() {
        String day = LocalDate.now().toString();
        List<Candidate> candidates = new ArrayList<>();
        candidates.addAll(stockAlertRule());
        candidates.addAll(deliveryRiskRule());
        candidates.addAll(arOverdueRule());
        candidates.addAll(apDueRule());
        candidates.addAll(slowMovingRule());

        int generated = 0;
        int skipped = 0;
        Map<String, Integer> byType = new LinkedHashMap<>();
        for (Candidate c : candidates) {
            String dedupKey = c.type() + ":" + day;
            AiSuggestionEntity existing = suggestionMapper.selectOne(
                    new LambdaQueryWrapper<AiSuggestionEntity>().eq(AiSuggestionEntity::getDedupKey, dedupKey));
            if (existing != null) {
                skipped++;
                continue;
            }
            AiSuggestionEntity e = new AiSuggestionEntity();
            e.setType(c.type());
            e.setSeverity(c.severity());
            e.setTitle(c.title());
            e.setContent(c.content());
            e.setEvidenceJson(c.evidenceJson());
            e.setDedupKey(dedupKey);
            e.setStatus("new");
            e.setSource("rule");
            try {
                suggestionMapper.insert(e);
                generated++;
                byType.merge(c.type(), 1, Integer::sum);
            } catch (DuplicateKeyException dup) {
                skipped++;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("generated", generated);
        result.put("skipped", skipped);
        result.put("byType", byType);
        result.put("scannedAt", LocalDateTime.now().toString());
        log.info("suggestion scan: generated={} skipped={} byType={}", generated, skipped, byType);
        return result;
    }

    public Page<AiSuggestionEntity> page(long page, long size, String status, String type) {
        return suggestionMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<AiSuggestionEntity>()
                        .eq(status != null && !status.isBlank(), AiSuggestionEntity::getStatus, status)
                        .eq(type != null && !type.isBlank(), AiSuggestionEntity::getType, type)
                        .orderByDesc(AiSuggestionEntity::getId));
    }

    public Map<String, Object> counts() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("new", suggestionMapper.selectCount(
                new LambdaQueryWrapper<AiSuggestionEntity>().eq(AiSuggestionEntity::getStatus, "new")));
        m.put("total", suggestionMapper.selectCount(null));
        return m;
    }

    public AiSuggestionEntity markRead(Long id) {
        return transition(id, "read");
    }

    public AiSuggestionEntity dismiss(Long id) {
        return transition(id, "dismissed");
    }

    private AiSuggestionEntity transition(Long id, String status) {
        AiSuggestionEntity e = suggestionMapper.selectById(id);
        if (e == null) {
            throw new BizException(404, "建议不存在: " + id);
        }
        e.setStatus(status);
        suggestionMapper.updateById(e);
        return e;
    }

    /* ---------- 规则 ---------- */

    private List<Candidate> stockAlertRule() {
        List<Map<String, Object>> alerts = inventoryService.alerts();
        if (alerts.isEmpty()) {
            return List.of();
        }
        StringBuilder sb = new StringBuilder();
        sb.append("以下物料现存量已低于安全库存，建议尽快安排补货（可让 Agent 生成采购草稿）：\n");
        int shown = 0;
        for (Map<String, Object> a : alerts) {
            if (shown++ >= 20) {
                break;
            }
            sb.append("- ").append(a.get("code")).append(" ").append(a.get("name"))
                    .append("：现存 ").append(a.get("qty")).append(" / 安全 ").append(a.get("safetyStock"))
                    .append("，缺口 ").append(a.get("gap")).append('\n');
        }
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("count", alerts.size());
        evidence.put("items", alerts.size() > 20 ? alerts.subList(0, 20) : alerts);
        return List.of(new Candidate("stock_alert", "warn",
                "安全库存预警：" + alerts.size() + " 项物料低于安全库存",
                sb.toString(), toJson(evidence)));
    }

    private List<Candidate> deliveryRiskRule() {
        DeliveryRiskService.Report report;
        try {
            report = deliveryRiskService.analyze(null, null);
        } catch (BizException e) {
            return List.of();
        }
        JsonNode risks = report.data().path("risks");
        if (!risks.isArray() || risks.isEmpty()) {
            return List.of();
        }
        int high = 0;
        int medium = 0;
        StringBuilder sb = new StringBuilder("以下销售订单存在交付风险，建议优先处理：\n");
        List<Map<String, Object>> topOrders = new ArrayList<>();
        int shown = 0;
        for (JsonNode r : risks) {
            String level = r.path("riskLevel").asText();
            if ("high".equals(level)) {
                high++;
            } else if ("medium".equals(level)) {
                medium++;
            }
            if (shown++ < 10) {
                sb.append("- ").append(r.path("docNo").asText())
                        .append("（").append(r.path("riskLevel").asText()).append("）：")
                        .append(r.path("reasons").asText()).append('\n');
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("orderId", r.path("orderId").asLong());
                item.put("docNo", r.path("docNo").asText());
                item.put("riskLevel", level);
                item.put("reasons", r.path("reasons").asText());
                topOrders.add(item);
            }
        }
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("high", high);
        evidence.put("medium", medium);
        evidence.put("riskOrders", risks.size());
        evidence.put("orders", topOrders);
        evidence.put("calc", report.calc());
        return List.of(new Candidate("delivery_risk", high > 0 ? "critical" : "warn",
                "交付风险：" + high + " 高 / " + medium + " 中（共 " + risks.size() + " 单在险）",
                sb.toString(), toJson(evidence)));
    }

    private List<Candidate> arOverdueRule() {
        Map<String, Object> aging = glService.aging("receivable");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) aging.get("rows");
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        BigDecimal overdueTotal = BigDecimal.ZERO;
        int overdueCount = 0;
        boolean deep = false;
        StringBuilder sb = new StringBuilder("以下应收已逾期，建议尽快催收：\n");
        int shown = 0;
        for (Map<String, Object> row : rows) {
            String bucket = String.valueOf(row.get("bucket"));
            if ("未到期".equals(bucket)) {
                continue;
            }
            overdueCount++;
            BigDecimal amount = (BigDecimal) row.get("amount");
            overdueTotal = overdueTotal.add(amount);
            long days = row.get("overdueDays") instanceof Number n ? n.longValue() : 0;
            if (days > 30) {
                deep = true;
            }
            if (shown++ < 15) {
                sb.append("- ").append(row.get("docNo")).append(" ").append(row.get("partner"))
                        .append("：").append(amount).append("（逾期 ").append(days).append(" 天）\n");
            }
        }
        if (overdueCount == 0) {
            return List.of();
        }
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("count", overdueCount);
        evidence.put("total", overdueTotal);
        evidence.put("bucketTotals", aging.get("bucketTotals"));
        return List.of(new Candidate("ar_overdue", deep ? "critical" : "warn",
                "应收超期：" + overdueCount + " 笔合计 ¥" + overdueTotal.toPlainString(),
                sb.toString(), toJson(evidence)));
    }

    private List<Candidate> apDueRule() {
        Map<String, Object> aging = glService.aging("payable");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) aging.get("rows");
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        LocalDate today = LocalDate.now();
        LocalDate horizon = today.plusDays(AP_UPCOMING_DAYS);
        BigDecimal upcomingTotal = BigDecimal.ZERO;
        BigDecimal overdueTotal = BigDecimal.ZERO;
        int upcoming = 0;
        int overdue = 0;
        StringBuilder sb = new StringBuilder("应付账款到期提醒（未来 " + AP_UPCOMING_DAYS + " 天）：\n");
        for (Map<String, Object> row : rows) {
            BigDecimal amount = (BigDecimal) row.get("amount");
            Object dueObj = row.get("dueDate");
            if (!(dueObj instanceof LocalDate dueDate)) {
                continue;
            }
            if (dueDate.isBefore(today)) {
                overdue++;
                overdueTotal = overdueTotal.add(amount);
            } else if (!dueDate.isAfter(horizon)) {
                upcoming++;
                upcomingTotal = upcomingTotal.add(amount);
                sb.append("- ").append(row.get("docNo")).append(" ").append(row.get("partner"))
                        .append("：").append(amount).append("（到期 ").append(dueDate).append("）\n");
            }
        }
        if (upcoming == 0 && overdue == 0) {
            return List.of();
        }
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("upcomingCount", upcoming);
        evidence.put("upcomingTotal", upcomingTotal);
        evidence.put("overdueCount", overdue);
        evidence.put("overdueTotal", overdueTotal);
        return List.of(new Candidate("ap_due", overdue > 0 ? "warn" : "info",
                "应付到期：" + upcoming + " 笔近 " + AP_UPCOMING_DAYS + " 日到期 ¥" + upcomingTotal.toPlainString()
                        + (overdue > 0 ? "，另 " + overdue + " 笔已逾期 ¥" + overdueTotal.toPlainString() : ""),
                sb.toString(), toJson(evidence)));
    }

    private List<Candidate> slowMovingRule() {
        List<InvStockEntity> stocks = stockMapper.selectList(new LambdaQueryWrapper<InvStockEntity>()
                .gt(InvStockEntity::getQty, BigDecimal.ZERO));
        if (stocks.isEmpty()) {
            return List.of();
        }
        LocalDate today = LocalDate.now();
        LocalDateTime cutoff = today.minusDays(SLOW_MOVING_DAYS).atStartOfDay();
        List<Map<String, Object>> slow = new ArrayList<>();
        for (InvStockEntity s : stocks) {
            List<InvMovementEntity> lastOut = movementMapper.selectList(
                    new LambdaQueryWrapper<InvMovementEntity>()
                            .eq(InvMovementEntity::getWarehouseId, s.getWarehouseId())
                            .eq(InvMovementEntity::getMaterialId, s.getMaterialId())
                            .eq(InvMovementEntity::getDirection, 2)
                            .ge(InvMovementEntity::getMovedAt, cutoff)
                            .last("LIMIT 1"));
            if (!lastOut.isEmpty()) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("warehouseId", s.getWarehouseId());
            item.put("materialId", s.getMaterialId());
            item.put("qty", s.getQty());
            slow.add(item);
        }
        if (slow.isEmpty()) {
            return List.of();
        }
        StringBuilder sb = new StringBuilder("以下库存连续 " + SLOW_MOVING_DAYS + " 天无出库，建议关注滞销/减值风险：\n");
        int shown = 0;
        for (Map<String, Object> item : slow) {
            if (shown++ >= 20) {
                break;
            }
            sb.append("- 仓库 ").append(item.get("warehouseId"))
                    .append(" 物料 ").append(item.get("materialId"))
                    .append("：现存 ").append(item.get("qty")).append('\n');
        }
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("count", slow.size());
        evidence.put("days", SLOW_MOVING_DAYS);
        evidence.put("items", slow.size() > 20 ? slow.subList(0, 20) : slow);
        return List.of(new Candidate("slow_moving", "info",
                "呆滞库存：" + slow.size() + " 个仓库×物料组合超 " + SLOW_MOVING_DAYS + " 天无出库",
                sb.toString(), toJson(evidence)));
    }

    private static String toJson(Object o) {
        try {
            return MAPPER.writeValueAsString(o);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private record Candidate(String type, String severity, String title, String content, String evidenceJson) {
    }
}
