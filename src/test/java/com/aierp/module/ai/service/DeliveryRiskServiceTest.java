package com.aierp.module.ai.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.ai.dsl.DslExecutor;
import com.aierp.module.inventory.entity.InvStockEntity;
import com.aierp.module.inventory.mapper.InvStockMapper;
import com.aierp.module.purchase.entity.PurOrderEntity;
import com.aierp.module.purchase.entity.PurOrderItemEntity;
import com.aierp.module.purchase.mapper.PurOrderItemMapper;
import com.aierp.module.purchase.mapper.PurOrderMapper;
import com.aierp.module.sale.entity.SalOrderEntity;
import com.aierp.module.sale.entity.SalOrderItemEntity;
import com.aierp.module.sale.mapper.SalOrderItemMapper;
import com.aierp.module.sale.mapper.SalOrderMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * C05/C06：交付风险批量查询与在途口径测试（R-02）。
 * 关键断言：查询次数与明细数量无关（批量）；口径文本随每次回答返回。
 */
class DeliveryRiskServiceTest {

    static {
        // 纯单测环境无 Spring 启动，手动初始化 MP 实体元数据（Lambda 条件解析依赖）
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(
                        new com.baomidou.mybatisplus.core.MybatisConfiguration(), ""),
                SalOrderEntity.class);
    }

    private SalOrderMapper orderMapper;
    private SalOrderItemMapper orderItemMapper;
    private InvStockMapper stockMapper;
    private PurOrderMapper purOrderMapper;
    private PurOrderItemMapper purOrderItemMapper;
    private DeliveryRiskService service;

    private static final ObjectMapper M = new ObjectMapper();

    @BeforeEach
    void setUp() {
        orderMapper = Mockito.mock(SalOrderMapper.class);
        orderItemMapper = Mockito.mock(SalOrderItemMapper.class);
        stockMapper = Mockito.mock(InvStockMapper.class);
        purOrderMapper = Mockito.mock(PurOrderMapper.class);
        purOrderItemMapper = Mockito.mock(PurOrderItemMapper.class);
        service = new DeliveryRiskService(orderMapper, orderItemMapper, stockMapper,
                purOrderMapper, purOrderItemMapper);
    }

    private static SalOrderEntity order(long id, LocalDate expectDate) {
        SalOrderEntity o = new SalOrderEntity();
        o.setId(id);
        o.setDocNo("SO-" + id);
        o.setStatus("approved");
        o.setExpectDate(expectDate);
        o.setTotalAmount(new BigDecimal("100"));
        return o;
    }

    private static SalOrderItemEntity item(long orderId, long materialId, String qty, String delivered) {
        SalOrderItemEntity it = new SalOrderItemEntity();
        it.setOrderId(orderId);
        it.setMaterialId(materialId);
        it.setQty(new BigDecimal(qty));
        it.setQtyDelivered(new BigDecimal(delivered));
        return it;
    }

    private static InvStockEntity stock(long materialId, String qty) {
        InvStockEntity s = new InvStockEntity();
        s.setMaterialId(materialId);
        s.setQty(new BigDecimal(qty));
        return s;
    }

    private static PurOrderEntity purOrder(long id, String status) {
        PurOrderEntity p = new PurOrderEntity();
        p.setId(id);
        p.setStatus(status);
        return p;
    }

    private static PurOrderItemEntity purItem(long orderId, long materialId, String qty, String received) {
        PurOrderItemEntity pi = new PurOrderItemEntity();
        pi.setOrderId(orderId);
        pi.setMaterialId(materialId);
        pi.setQty(new BigDecimal(qty));
        pi.setQtyReceived(new BigDecimal(received));
        return pi;
    }

    @Test
    void batchedQueriesIndependentOfItemCount() {
        // 3 订单 × 2 明细 = 6 明细，每明细在旧实现中会各查库存+在途
        List<SalOrderEntity> orders = List.of(
                order(1, LocalDate.now().plusDays(3)),
                order(2, LocalDate.now().minusDays(2)),
                order(3, LocalDate.now().plusDays(30)));
        List<SalOrderItemEntity> items = List.of(
                item(1, 100, "10", "0"),
                item(1, 200, "5", "5"),      // 已交付完，不参与物料收集
                item(2, 100, "8", "0"),
                item(2, 300, "4", "1"),
                item(3, 200, "6", "2"),
                item(3, 100, "3", "0"));

        when(orderMapper.selectList(any())).thenReturn(orders);
        when(orderItemMapper.selectList(any())).thenReturn(items);
        when(stockMapper.selectList(any())).thenReturn(List.of(
                stock(100, "5"), stock(200, "50"), stock(300, "1")));
        when(purOrderMapper.selectList(any())).thenReturn(List.of(purOrder(900, "approved")));
        when(purOrderItemMapper.selectList(any())).thenReturn(List.of(
                purItem(900, 100, "20", "4"),   // 在途 16
                purItem(900, 300, "10", "10"))); // 在途 0，不计

        DeliveryRiskService.Report report = service.analyze(null, null);

        // C05：每个 mapper 恰好 1 次（合计 5 次），与明细数无关
        verify(orderMapper, times(1)).selectList(any());
        verify(orderItemMapper, times(1)).selectList(any());
        verify(stockMapper, times(1)).selectList(any());
        verify(purOrderMapper, times(1)).selectList(any());
        verify(purOrderItemMapper, times(1)).selectList(any());

        ObjectNode data = report.data();
        assertEquals(3, data.get("analyzedOrders").asInt());
        // 订单1：物料100 现存5 < 未清10 → high；订单2：物料100 缺 + 逾期 → high；订单3：临期30天→low
        assertEquals(3, data.get("riskOrders").asInt());
        String risks = data.get("risks").toString();
        assertTrue(risks.contains("\"stockShortage\":true"));
        assertTrue(risks.contains("\"stockShortage\":false"));
        // 在途 16 出现在物料100的明细里
        assertTrue(risks.contains("\"purchaseInTransit\":16"));
        // 物料300 在途0（10-10）
        assertTrue(risks.contains("\"purchaseInTransit\":0"));
        // 订单2 已逾期
        assertTrue(risks.contains("已逾期"));
        // 订单3 临期（距今30天 > 7 不算临期）→ low，且原因为空
        assertTrue(risks.contains("\"riskLevel\":\"low\""));
    }

    @Test
    void calcAlwaysCarriesInTransitDefinition() {
        when(orderMapper.selectList(any())).thenReturn(List.of(order(1, LocalDate.now().plusDays(1))));
        when(orderItemMapper.selectList(any())).thenReturn(List.of(item(1, 100, "10", "0")));
        when(stockMapper.selectList(any())).thenReturn(List.of(stock(100, "100")));
        when(purOrderMapper.selectList(any())).thenReturn(List.of());
        when(purOrderItemMapper.selectList(any())).thenReturn(List.of());

        DeliveryRiskService.Report report = service.analyze(null, null);

        // C06：每次回答都引用在途口径
        assertNotNull(report.calc());
        assertTrue(report.calc().contains("approved"));
        assertTrue(report.calc().contains("qty-qty_received"));
        assertTrue(report.calc().contains("不含草稿/已关闭/已取消"));
        assertTrue(report.data().get("calc").asText().contains("在途"));
        assertTrue(report.data().get("queryMeta").get("inTransitDefinition").asText().contains("approved"));
    }

    @Test
    void inTransitOnlyCountsApprovedOpenQty() {
        when(orderMapper.selectList(any())).thenReturn(List.of(order(1, LocalDate.now().plusDays(1))));
        when(orderItemMapper.selectList(any())).thenReturn(List.of(item(1, 100, "30", "0")));
        when(stockMapper.selectList(any())).thenReturn(List.of(stock(100, "10")));
        // 仅 approved 单会进入下一批查询；qty-received>0 才计入在途
        when(purOrderMapper.selectList(any())).thenReturn(List.of(purOrder(900, "approved")));
        when(purOrderItemMapper.selectList(any())).thenReturn(List.of(
                purItem(900, 100, "30", "12"))); // 在途 18

        DeliveryRiskService.Report report = service.analyze(null, null);
        String risks = report.data().get("risks").toString();
        // 缺料判定不把在途算作可用量（10 < 30）→ shortage=true
        assertTrue(risks.contains("\"stockShortage\":true"));
        assertTrue(risks.contains("\"purchaseInTransit\":18"));
    }

    @Test
    void emptyApprovedOrdersThrows404() {
        when(orderMapper.selectList(any())).thenReturn(List.of());
        BizException ex = assertThrows(BizException.class, () -> service.analyze(null, null));
        assertEquals(404, ex.getCode());
        // 没有订单时不应再触发明细/库存/在途查询
        verify(orderItemMapper, times(0)).selectList(any());
        verify(stockMapper, times(0)).selectList(any());
        verify(purOrderMapper, times(0)).selectList(any());
    }

    @Test
    void dataScopeSelfOnlyApplied() {
        when(orderMapper.selectList(any())).thenReturn(List.of(order(1, LocalDate.now().plusDays(1))));
        when(orderItemMapper.selectList(any())).thenReturn(List.of(item(1, 100, "10", "0")));
        when(stockMapper.selectList(any())).thenReturn(List.of());
        when(purOrderMapper.selectList(any())).thenReturn(List.of());
        when(purOrderItemMapper.selectList(any())).thenReturn(List.of());

        service.analyze(1L, new DslExecutor.DataScope(3, 42L, null));
        // scope=3（本人）：订单查询必须带 create_by 条件
        verify(orderMapper, times(1)).selectList(Mockito.argThat(w ->
                w.getSqlSegment() != null && w.getSqlSegment().contains("create_by")));

        service.analyze(null, new DslExecutor.DataScope(1, 42L, null));
        // scope=1（全部）：不追加 create_by 条件
        verify(orderMapper, times(1)).selectList(Mockito.argThat(w ->
                w.getSqlSegment() != null && !w.getSqlSegment().contains("create_by")));
    }
}
