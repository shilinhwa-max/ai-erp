package com.aierp.module.mfg;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.inventory.service.InventoryService;
import com.aierp.module.mfg.dto.MfgIssueSaveReq;
import com.aierp.module.mfg.entity.MfgIssueEntity;
import com.aierp.module.mfg.entity.MfgIssueItemEntity;
import com.aierp.module.mfg.entity.MfgOrderEntity;
import com.aierp.module.mfg.entity.MfgOrderMaterialEntity;
import com.aierp.module.mfg.mapper.MfgIssueItemMapper;
import com.aierp.module.mfg.mapper.MfgIssueMapper;
import com.aierp.module.mfg.mapper.MfgOrderMaterialMapper;
import com.aierp.module.mfg.service.MfgIssueService;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 生产领退料：超领/超退拦截、过账库存联动 */
class MfgIssueServiceTest {

    private MfgIssueMapper issueMapper;
    private MfgIssueItemMapper itemMapper;
    private MfgOrderMaterialMapper orderMaterialMapper;
    private MfgOrderService orderService;
    private InventoryService inventoryService;
    private MfgIssueService service;

    @BeforeEach
    void setUp() {
        issueMapper = Mockito.mock(MfgIssueMapper.class);
        itemMapper = Mockito.mock(MfgIssueItemMapper.class);
        orderMaterialMapper = Mockito.mock(MfgOrderMaterialMapper.class);
        orderService = Mockito.mock(MfgOrderService.class);
        inventoryService = Mockito.mock(InventoryService.class);
        DocNoGenerator docNoGenerator = Mockito.mock(DocNoGenerator.class);
        EventPublisher eventPublisher = Mockito.mock(EventPublisher.class);
        CustomFieldService customFieldService = Mockito.mock(CustomFieldService.class);
        when(docNoGenerator.next("MI")).thenReturn("MI-20261019-0001");
        when(customFieldService.validateAndNormalizeExt(eq("mfg_issue"), any())).thenReturn(Map.of());
        when(customFieldService.serializeExt(any())).thenReturn("{}");
        service = new MfgIssueService(issueMapper, itemMapper, orderMaterialMapper, orderService,
                inventoryService, docNoGenerator, eventPublisher, customFieldService);

        MfgOrderEntity order = new MfgOrderEntity();
        order.setId(1L);
        order.setStatus("released");
        order.setPlanQty(new BigDecimal("10"));
        when(orderService.require(1L)).thenReturn(order);
        when(issueMapper.insert(any(MfgIssueEntity.class))).thenAnswer(inv -> {
            inv.getArgument(0, MfgIssueEntity.class).setId(50L);
            return 1;
        });
    }

    private MfgIssueSaveReq req(String type, String qty) {
        MfgIssueSaveReq req = new MfgIssueSaveReq();
        req.setOrderId(1L);
        req.setIssueType(type);
        req.setWarehouseId(10L);
        MfgIssueSaveReq.Item item = new MfgIssueSaveReq.Item();
        item.setMaterialId(2L);
        item.setQty(new BigDecimal(qty));
        req.setItems(List.of(item));
        return req;
    }

    private MfgOrderMaterialEntity orderMaterial(String required, String issued, String returned) {
        MfgOrderMaterialEntity om = new MfgOrderMaterialEntity();
        om.setOrderId(1L);
        om.setMaterialId(2L);
        om.setRequiredQty(new BigDecimal(required));
        om.setIssuedQty(new BigDecimal(issued));
        om.setReturnedQty(new BigDecimal(returned));
        om.setUnitCost(new BigDecimal("5"));
        return om;
    }

    @Test
    @DisplayName("超领 → 400，不落单")
    void overIssueRejected() {
        when(orderService.requireMaterial(1L, 2L)).thenReturn(orderMaterial("10", "8", "0"));
        BizException e = assertThrows(BizException.class, () -> service.create(req("issue", "3")));
        assertEquals(400, e.getCode());
        assertTrue(e.getMessage().contains("超领"));
        verify(issueMapper, never()).insert(any(MfgIssueEntity.class));
    }

    @Test
    @DisplayName("退料超量 → 400")
    void overReturnRejected() {
        when(orderService.requireMaterial(1L, 2L)).thenReturn(orderMaterial("10", "5", "1"));
        BizException e = assertThrows(BizException.class, () -> service.create(req("return", "5")));
        assertEquals(400, e.getCode());
        assertTrue(e.getMessage().contains("退料超量"));
    }

    @Test
    @DisplayName("领料创建：允许领用剩余量（含已退部分）")
    void issueWithinRemain() {
        when(orderService.requireMaterial(1L, 2L)).thenReturn(orderMaterial("10", "8", "1"));
        Long id = service.create(req("issue", "3"));
        assertEquals(50L, id);
        verify(itemMapper).insert(any(MfgIssueItemEntity.class));
    }

    @Test
    @DisplayName("领料过账：出库并累计已领，刷新订单状态")
    void postIssue() {
        MfgIssueEntity doc = new MfgIssueEntity();
        doc.setId(50L);
        doc.setDocNo("MI-20261019-0001");
        doc.setOrderId(1L);
        doc.setIssueType("issue");
        doc.setWarehouseId(10L);
        doc.setStatus("draft");
        when(issueMapper.selectById(50L)).thenReturn(doc);
        MfgIssueItemEntity row = new MfgIssueItemEntity();
        row.setId(60L);
        row.setIssueId(50L);
        row.setMaterialId(2L);
        row.setQty(new BigDecimal("4"));
        when(itemMapper.selectList(any())).thenReturn(List.of(row));
        MfgOrderMaterialEntity om = orderMaterial("10", "2", "0");
        when(orderService.requireMaterial(1L, 2L)).thenReturn(om);
        when(inventoryService.stockOut(eq(10L), eq(2L), any(), any(), eq("mfg_issue"), eq(50L), eq(9L)))
                .thenReturn(new BigDecimal("5.5"));

        service.post(50L, 9L);

        assertEquals("posted", doc.getStatus());
        assertEquals(0, new BigDecimal("6").compareTo(om.getIssuedQty()));
        assertEquals(0, new BigDecimal("5.5").compareTo(om.getUnitCost()));
        assertEquals(0, new BigDecimal("22.00").compareTo(row.getAmount()));
        verify(orderService).refreshStatus(1L);
    }

    @Test
    @DisplayName("退料过账：按最近领料成本入库并累计已退")
    void postReturn() {
        MfgIssueEntity doc = new MfgIssueEntity();
        doc.setId(51L);
        doc.setDocNo("MI-20261019-0002");
        doc.setOrderId(1L);
        doc.setIssueType("return");
        doc.setWarehouseId(10L);
        doc.setStatus("draft");
        when(issueMapper.selectById(51L)).thenReturn(doc);
        MfgIssueItemEntity row = new MfgIssueItemEntity();
        row.setId(61L);
        row.setIssueId(51L);
        row.setMaterialId(2L);
        row.setQty(new BigDecimal("2"));
        when(itemMapper.selectList(any())).thenReturn(List.of(row));
        MfgOrderMaterialEntity om = orderMaterial("10", "6", "0");
        when(orderService.requireMaterial(1L, 2L)).thenReturn(om);

        service.post(51L, 9L);

        assertEquals(0, new BigDecimal("2").compareTo(om.getReturnedQty()));
        verify(inventoryService).stockIn(eq(10L), eq(2L), any(), eq(new BigDecimal("5")), any(),
                eq("mfg_return"), eq(51L), eq(9L));
        assertEquals("posted", doc.getStatus());
    }
}
