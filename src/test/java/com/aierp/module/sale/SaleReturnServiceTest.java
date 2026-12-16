package com.aierp.module.sale;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.inventory.entity.InvStockEntity;
import com.aierp.module.inventory.service.InventoryService;
import com.aierp.module.sale.dto.SalReturnSaveReq;
import com.aierp.module.sale.entity.SalReturnEntity;
import com.aierp.module.sale.entity.SalReturnItemEntity;
import com.aierp.module.sale.mapper.SalReturnItemMapper;
import com.aierp.module.sale.mapper.SalReturnMapper;
import com.aierp.module.sale.service.SaleReturnService;
import com.aierp.module.system.service.CustomFieldService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 销售退货：草稿 → 过账（退货入库，成本按当前移动平均口径）
 */
class SaleReturnServiceTest {

    private SalReturnMapper returnMapper;
    private SalReturnItemMapper itemMapper;
    private InventoryService inventoryService;
    private DocNoGenerator docNoGenerator;
    private EventPublisher eventPublisher;
    private CustomFieldService customFieldService;
    private SaleReturnService service;

    @BeforeEach
    void setUp() {
        returnMapper = Mockito.mock(SalReturnMapper.class);
        itemMapper = Mockito.mock(SalReturnItemMapper.class);
        inventoryService = Mockito.mock(InventoryService.class);
        docNoGenerator = Mockito.mock(DocNoGenerator.class);
        eventPublisher = Mockito.mock(EventPublisher.class);
        customFieldService = Mockito.mock(CustomFieldService.class);
        service = new SaleReturnService(returnMapper, itemMapper, inventoryService,
                docNoGenerator, eventPublisher, customFieldService);

        when(docNoGenerator.next("SR")).thenReturn("SR-20261016-0001");
        when(customFieldService.validateAndNormalizeExt(eq("sale_return"), any())).thenReturn(Map.of());
        when(customFieldService.serializeExt(any())).thenReturn("{}");
        when(returnMapper.insert(any(SalReturnEntity.class))).thenAnswer(inv -> {
            inv.getArgument(0, SalReturnEntity.class).setId(41L);
            return 1;
        });
    }

    private SalReturnSaveReq req(SalReturnSaveReq.Item... items) {
        SalReturnSaveReq req = new SalReturnSaveReq();
        req.setCustomerId(3L);
        req.setWarehouseId(1L);
        req.setReturnDate(LocalDate.of(2026, 10, 16));
        req.setItems(List.of(items));
        return req;
    }

    private SalReturnSaveReq.Item item(Long materialId, String qty, String price) {
        SalReturnSaveReq.Item item = new SalReturnSaveReq.Item();
        item.setMaterialId(materialId);
        item.setQty(new BigDecimal(qty));
        item.setPrice(new BigDecimal(price));
        return item;
    }

    private SalReturnEntity draftDoc() {
        SalReturnEntity doc = new SalReturnEntity();
        doc.setId(5L);
        doc.setDocNo("SR-20261016-0001");
        doc.setCustomerId(3L);
        doc.setWarehouseId(1L);
        doc.setStatus("draft");
        return doc;
    }

    private SalReturnItemEntity itemRow(String qty) {
        SalReturnItemEntity row = new SalReturnItemEntity();
        row.setId(51L);
        row.setReturnId(5L);
        row.setLineNo(1);
        row.setMaterialId(7L);
        row.setQty(new BigDecimal(qty));
        row.setPrice(new BigDecimal("100"));
        return row;
    }

    @Test
    @DisplayName("建单：草稿 + 单号 SR + 明细落库")
    void createDraft() {
        Long id = service.create(req(item(7L, "2", "100")));

        assertEquals(41L, id);
        org.mockito.ArgumentCaptor<SalReturnEntity> cap =
                org.mockito.ArgumentCaptor.forClass(SalReturnEntity.class);
        verify(returnMapper).insert(cap.capture());
        assertEquals("draft", cap.getValue().getStatus());
        assertEquals("SR-20261016-0001", cap.getValue().getDocNo());
        verify(itemMapper).insert(any(SalReturnItemEntity.class));
    }

    @Test
    @DisplayName("过账：按当前移动平均成本入库")
    void postStockInAtCurrentAvg() {
        SalReturnEntity doc = draftDoc();
        when(returnMapper.selectById(5L)).thenReturn(doc);
        when(itemMapper.selectList(any())).thenReturn(List.of(itemRow("2")));
        InvStockEntity stock = new InvStockEntity();
        stock.setQty(new BigDecimal("50"));
        stock.setAvgCost(new BigDecimal("20.0000"));
        when(inventoryService.getStock(1L, 7L)).thenReturn(stock);

        service.post(5L, 9L);

        verify(inventoryService).stockIn(1L, 7L, new BigDecimal("2"), new BigDecimal("20.0000"),
                null, "sale_return", 5L, 9L);
        assertEquals("posted", doc.getStatus());
        verify(returnMapper).updateById(doc);
    }

    @Test
    @DisplayName("无库存记录退货入库按 0 成本")
    void postNoStockZeroCost() {
        when(returnMapper.selectById(5L)).thenReturn(draftDoc());
        when(itemMapper.selectList(any())).thenReturn(List.of(itemRow("2")));
        when(inventoryService.getStock(1L, 7L)).thenReturn(null);

        service.post(5L, 9L);

        verify(inventoryService).stockIn(1L, 7L, new BigDecimal("2"), BigDecimal.ZERO,
                null, "sale_return", 5L, 9L);
    }

    @Test
    @DisplayName("非草稿过账拒绝（400）")
    void postNonDraftRejected() {
        SalReturnEntity doc = draftDoc();
        doc.setStatus("posted");
        when(returnMapper.selectById(5L)).thenReturn(doc);

        BizException e = assertThrows(BizException.class, () -> service.post(5L, 9L));
        assertEquals(400, e.getCode());
        verify(inventoryService, never()).stockIn(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("无明细过账拒绝（400）")
    void postEmptyItemsRejected() {
        when(returnMapper.selectById(5L)).thenReturn(draftDoc());
        when(itemMapper.selectList(any())).thenReturn(List.of());

        BizException e = assertThrows(BizException.class, () -> service.post(5L, 9L));
        assertEquals(400, e.getCode());
    }

    @Test
    @DisplayName("草稿可删；已过账不可删（400）")
    void deleteRules() {
        when(returnMapper.selectById(5L)).thenReturn(draftDoc());
        service.delete(5L);
        verify(returnMapper).deleteById(5L);
        verify(itemMapper).delete(any());

        SalReturnEntity posted = draftDoc();
        posted.setStatus("posted");
        when(returnMapper.selectById(5L)).thenReturn(posted);
        BizException e = assertThrows(BizException.class, () -> service.delete(5L));
        assertEquals(400, e.getCode());
        verify(returnMapper, times(1)).deleteById(5L);
    }

    @Test
    @DisplayName("单据不存在 404")
    void notFound() {
        when(returnMapper.selectById(99L)).thenReturn(null);
        BizException e = assertThrows(BizException.class, () -> service.require(99L));
        assertEquals(404, e.getCode());
    }
}
