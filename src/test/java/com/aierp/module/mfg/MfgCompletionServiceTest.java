package com.aierp.module.mfg;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.inventory.service.InventoryService;
import com.aierp.module.mfg.dto.MfgCompletionSaveReq;
import com.aierp.module.mfg.entity.MfgCompletionEntity;
import com.aierp.module.mfg.entity.MfgOrderEntity;
import com.aierp.module.mfg.mapper.MfgCompletionMapper;
import com.aierp.module.mfg.service.MfgCompletionService;
import com.aierp.module.mfg.service.MfgOrderService;
import com.aierp.module.system.service.CustomFieldService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 完工入库：超产拦截、分批成本分摊与尾差吸收 */
class MfgCompletionServiceTest {

    private MfgCompletionMapper completionMapper;
    private MfgOrderService orderService;
    private InventoryService inventoryService;
    private MfgCompletionService service;
    private MfgOrderEntity order;

    @BeforeEach
    void setUp() {
        completionMapper = Mockito.mock(MfgCompletionMapper.class);
        orderService = Mockito.mock(MfgOrderService.class);
        inventoryService = Mockito.mock(InventoryService.class);
        DocNoGenerator docNoGenerator = Mockito.mock(DocNoGenerator.class);
        EventPublisher eventPublisher = Mockito.mock(EventPublisher.class);
        CustomFieldService customFieldService = Mockito.mock(CustomFieldService.class);
        when(docNoGenerator.next("MC")).thenReturn("MC-20261019-0001");
        when(customFieldService.validateAndNormalizeExt(eq("mfg_completion"), any())).thenReturn(Map.of());
        when(customFieldService.serializeExt(any())).thenReturn("{}");
        when(completionMapper.insert(any(MfgCompletionEntity.class))).thenAnswer(inv -> {
            inv.getArgument(0, MfgCompletionEntity.class).setId(70L);
            return 1;
        });
        service = new MfgCompletionService(completionMapper, orderService, inventoryService,
                docNoGenerator, eventPublisher, customFieldService);

        order = new MfgOrderEntity();
        order.setId(1L);
        order.setStatus("in_progress");
        order.setMaterialId(1L);
        order.setPlanQty(new BigDecimal("10"));
        order.setCompletedQty(BigDecimal.ZERO);
        when(orderService.require(1L)).thenReturn(order);
    }

    private MfgCompletionSaveReq req(String qty) {
        MfgCompletionSaveReq req = new MfgCompletionSaveReq();
        req.setOrderId(1L);
        req.setWarehouseId(20L);
        req.setQty(new BigDecimal(qty));
        return req;
    }

    @Test
    @DisplayName("完工量超出计划剩余 → 400")
    void overCompletionRejected() {
        order.setCompletedQty(new BigDecimal("8"));
        BizException e = assertThrows(BizException.class, () -> service.create(req("3")));
        assertEquals(400, e.getCode());
        verify(completionMapper, never()).insert(any(MfgCompletionEntity.class));
    }

    @Test
    @DisplayName("非最后一批：单位成本 = 累计材料成本 / 计划产量")
    void partialCompletionUnitCost() {
        MfgCompletionEntity doc = new MfgCompletionEntity();
        doc.setId(70L);
        doc.setDocNo("MC-20261019-0001");
        doc.setOrderId(1L);
        doc.setWarehouseId(20L);
        doc.setQty(new BigDecimal("4"));
        doc.setStatus("draft");
        when(completionMapper.selectById(70L)).thenReturn(doc);
        when(orderService.materialCost(1L)).thenReturn(new BigDecimal("100"));
        when(completionMapper.selectList(any())).thenReturn(List.of());

        service.post(70L, 9L);

        // 100 / 10 = 10 元/件 → 4 件 = 40
        assertEquals(0, new BigDecimal("10").compareTo(doc.getUnitCost()));
        assertEquals(0, new BigDecimal("40.00").compareTo(doc.getAmount()));
        assertEquals(0, new BigDecimal("4").compareTo(order.getCompletedQty()));
        verify(inventoryService).stockIn(eq(20L), eq(1L), any(), any(),
                eq("mfg_completion"), eq(70L), eq(9L));
    }

    @Test
    @DisplayName("最后一批：吸收尾差（累计成本 - 已入库成本）")
    void lastBatchAbsorbsRemainder() {
        order.setCompletedQty(new BigDecimal("6"));
        MfgCompletionEntity doc = new MfgCompletionEntity();
        doc.setId(71L);
        doc.setDocNo("MC-20261019-0002");
        doc.setOrderId(1L);
        doc.setWarehouseId(20L);
        doc.setQty(new BigDecimal("4"));
        doc.setStatus("draft");
        when(completionMapper.selectById(71L)).thenReturn(doc);
        when(orderService.materialCost(1L)).thenReturn(new BigDecimal("105"));
        MfgCompletionEntity posted = new MfgCompletionEntity();
        posted.setStatus("posted");
        posted.setAmount(new BigDecimal("60"));
        when(completionMapper.selectList(any())).thenReturn(List.of(posted));

        service.post(71L, 9L);

        // (105 - 60) / 4 = 11.25
        assertEquals(0, new BigDecimal("11.25").compareTo(doc.getUnitCost()));
        assertEquals(0, new BigDecimal("45.00").compareTo(doc.getAmount()));
        assertEquals(0, new BigDecimal("10").compareTo(order.getCompletedQty()));
        verify(orderService).refreshStatus(1L);
    }
}
