package com.aierp.module.ai.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.ai.entity.AiSuggestionEntity;
import com.aierp.module.ai.mapper.AiSuggestionMapper;
import com.aierp.module.finance.service.GlService;
import com.aierp.module.inventory.entity.InvStockEntity;
import com.aierp.module.inventory.mapper.InvMovementMapper;
import com.aierp.module.inventory.mapper.InvStockMapper;
import com.aierp.module.inventory.service.InventoryService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * V18 建议引擎单测：5 规则生成、同日去重、状态流转、计数。
 */
@ExtendWith(MockitoExtension.class)
class SuggestionServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Mock
    private AiSuggestionMapper suggestionMapper;
    @Mock
    private InventoryService inventoryService;
    @Mock
    private DeliveryRiskService deliveryRiskService;
    @Mock
    private GlService glService;
    @Mock
    private InvStockMapper stockMapper;
    @Mock
    private InvMovementMapper movementMapper;

    @InjectMocks
    private SuggestionService service;

    private Map<String, Object> alert(long materialId, String code, String qty, String safety, String gap) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("warehouseId", 1L);
        m.put("materialId", materialId);
        m.put("code", code);
        m.put("name", code + " 物料");
        m.put("qty", new BigDecimal(qty));
        m.put("safetyStock", new BigDecimal(safety));
        m.put("gap", new BigDecimal(gap));
        return m;
    }

    private DeliveryRiskService.Report riskReport(String... levels) {
        ObjectNode data = MAPPER.createObjectNode();
        var risks = data.putArray("risks");
        for (int i = 0; i < levels.length; i++) {
            ObjectNode r = risks.addObject();
            r.put("orderId", 100L + i);
            r.put("docNo", "SO-" + (i + 1));
            r.put("riskLevel", levels[i]);
            r.put("reasons", "缺料");
        }
        return new DeliveryRiskService.Report(data, "test-calc");
    }

    private Map<String, Object> agingRows(List<Map<String, Object>> rows) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("rows", rows);
        m.put("bucketTotals", Map.of());
        return m;
    }

    private Map<String, Object> arRow(String docNo, String amount, long overdueDays) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("docNo", docNo);
        m.put("partner", "客户A");
        m.put("amount", new BigDecimal(amount));
        m.put("dueDate", LocalDate.now().minusDays(overdueDays));
        m.put("bucket", overdueDays > 0 ? "逾期1-30天" : "未到期");
        m.put("overdueDays", overdueDays);
        m.put("no", null);
        return m;
    }

    @Test
    void scanGeneratesAllFiveRulesWithSeverityAndDedupKeys() {
        when(inventoryService.alerts()).thenReturn(List.of(
                alert(1L, "M-001", "2", "10", "8"),
                alert(2L, "M-002", "1", "5", "4")));
        when(deliveryRiskService.analyze(isNull(), isNull())).thenReturn(riskReport("high", "medium"));
        when(glService.aging("receivable")).thenReturn(agingRows(List.of(arRow("AR-1", "1000", 45))));
        when(glService.aging("payable")).thenReturn(agingRows(List.of(
                agingPayableRow("AP-1", LocalDate.now().plusDays(3)))));
        InvStockEntity stock = new InvStockEntity();
        stock.setWarehouseId(1L);
        stock.setMaterialId(9L);
        stock.setQty(new BigDecimal("7"));
        when(stockMapper.selectList(any())).thenReturn(List.of(stock));
        when(movementMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> result = service.scan();

        assertEquals(5, result.get("generated"));
        assertEquals(0, result.get("skipped"));
        @SuppressWarnings("unchecked")
        Map<String, Integer> byType = (Map<String, Integer>) result.get("byType");
        assertEquals(1, byType.get("stock_alert"));
        assertEquals(1, byType.get("delivery_risk"));
        assertEquals(1, byType.get("ar_overdue"));
        assertEquals(1, byType.get("ap_due"));
        assertEquals(1, byType.get("slow_moving"));

        ArgumentCaptor<AiSuggestionEntity> captor = ArgumentCaptor.forClass(AiSuggestionEntity.class);
        verify(suggestionMapper, org.mockito.Mockito.times(5)).insert(captor.capture());
        Map<String, AiSuggestionEntity> byTypeEntities = new LinkedHashMap<>();
        captor.getAllValues().forEach(e -> byTypeEntities.put(e.getType(), e));
        String day = LocalDate.now().toString();
        for (AiSuggestionEntity e : captor.getAllValues()) {
            assertEquals(e.getType() + ":" + day, e.getDedupKey());
            assertEquals("new", e.getStatus());
            assertEquals("rule", e.getSource());
            assertTrue(e.getEvidenceJson().startsWith("{"));
        }
        assertEquals("warn", byTypeEntities.get("stock_alert").getSeverity());
        assertEquals("critical", byTypeEntities.get("delivery_risk").getSeverity());
        assertEquals("critical", byTypeEntities.get("ar_overdue").getSeverity());
        assertEquals("info", byTypeEntities.get("ap_due").getSeverity());
        assertEquals("info", byTypeEntities.get("slow_moving").getSeverity());
        assertTrue(byTypeEntities.get("stock_alert").getTitle().contains("2 项物料"));
        assertTrue(byTypeEntities.get("delivery_risk").getTitle().contains("1 高 / 1 中"));
    }

    private Map<String, Object> agingPayableRow(String docNo, LocalDate dueDate) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("docNo", docNo);
        m.put("partner", "供应商B");
        m.put("amount", new BigDecimal("500"));
        m.put("dueDate", dueDate);
        m.put("bucket", "未到期");
        m.put("overdueDays", 0);
        return m;
    }

    @Test
    void scanSkipsDuplicateSameDay() {
        when(inventoryService.alerts()).thenReturn(List.of(alert(1L, "M-001", "2", "10", "8")));
        when(deliveryRiskService.analyze(isNull(), isNull())).thenReturn(riskReport());
        when(glService.aging("receivable")).thenReturn(agingRows(List.of()));
        when(glService.aging("payable")).thenReturn(agingRows(List.of()));
        when(stockMapper.selectList(any())).thenReturn(List.of());
        AiSuggestionEntity existing = new AiSuggestionEntity();
        existing.setId(1L);
        when(suggestionMapper.selectOne(any())).thenReturn(existing);

        Map<String, Object> result = service.scan();

        assertEquals(0, result.get("generated"));
        assertEquals(1, result.get("skipped"));
        verify(suggestionMapper, never()).insert(any(AiSuggestionEntity.class));
    }

    @Test
    void deliveryRiskRuleSwallowsNoOrderBizException() {
        when(inventoryService.alerts()).thenReturn(List.of());
        when(deliveryRiskService.analyze(isNull(), isNull())).thenThrow(new BizException(404, "没有可分析的订单"));
        when(glService.aging("receivable")).thenReturn(agingRows(List.of()));
        when(glService.aging("payable")).thenReturn(agingRows(List.of()));
        when(stockMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> result = service.scan();

        assertEquals(0, result.get("generated"));
        assertEquals(0, result.get("skipped"));
    }

    @Test
    void markReadTransitionsStatus() {
        AiSuggestionEntity e = new AiSuggestionEntity();
        e.setId(5L);
        e.setStatus("new");
        when(suggestionMapper.selectById(5L)).thenReturn(e);

        AiSuggestionEntity updated = service.markRead(5L);

        assertEquals("read", updated.getStatus());
        verify(suggestionMapper).updateById(e);
    }

    @Test
    void dismissMissingSuggestionThrows404() {
        when(suggestionMapper.selectById(eq(99L))).thenReturn(null);

        BizException ex = assertThrows(BizException.class, () -> service.dismiss(99L));

        assertEquals(404, ex.getCode());
        verify(suggestionMapper, never()).updateById(any(AiSuggestionEntity.class));
    }

    @Test
    void countsReturnsNewAndTotal() {
        when(suggestionMapper.selectCount(any())).thenReturn(3L, 10L);

        Map<String, Object> counts = service.counts();

        assertEquals(3L, counts.get("new"));
        assertEquals(10L, counts.get("total"));
    }
}
