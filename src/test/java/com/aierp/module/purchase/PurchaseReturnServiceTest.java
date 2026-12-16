package com.aierp.module.purchase;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.inventory.service.InventoryService;
import com.aierp.module.purchase.dto.PurReturnSaveReq;
import com.aierp.module.purchase.entity.PurReturnEntity;
import com.aierp.module.purchase.entity.PurReturnItemEntity;
import com.aierp.module.purchase.mapper.PurReturnItemMapper;
import com.aierp.module.purchase.mapper.PurReturnMapper;
import com.aierp.module.purchase.service.PurchaseReturnService;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 采购退货：草稿 → 过账（退货出库，成本按当前移动平均口径）
 */
class PurchaseReturnServiceTest {

    private PurReturnMapper returnMapper;
    private PurReturnItemMapper itemMapper;
    private InventoryService inventoryService;
    private DocNoGenerator docNoGenerator;
    private EventPublisher eventPublisher;
    private CustomFieldService customFieldService;
    private PurchaseReturnService service;

    @BeforeEach
    void setUp() {
        returnMapper = Mockito.mock(PurReturnMapper.class);
        itemMapper = Mockito.mock(PurReturnItemMapper.class);
        inventoryService = Mockito.mock(InventoryService.class);
        docNoGenerator = Mockito.mock(DocNoGenerator.class);
        eventPublisher = Mockito.mock(EventPublisher.class);
        customFieldService = Mockito.mock(CustomFieldService.class);
        service = new PurchaseReturnService(returnMapper, itemMapper, inventoryService,
                docNoGenerator, eventPublisher, customFieldService);

        when(docNoGenerator.next("PR")).thenReturn("PR-20261016-0001");
        when(customFieldService.validateAndNormalizeExt(eq("purchase_return"), any())).thenReturn(Map.of());
        when(customFieldService.serializeExt(any())).thenReturn("{}");
        when(returnMapper.insert(any(PurReturnEntity.class))).thenAnswer(inv -> {
            inv.getArgument(0, PurReturnEntity.class).setId(61L);
            return 1;
        });
    }

    private PurReturnSaveReq req(PurReturnSaveReq.Item... items) {
        PurReturnSaveReq req = new PurReturnSaveReq();
        req.setSupplierId(4L);
        req.setWarehouseId(1L);
        req.setReturnDate(LocalDate.of(2026, 10, 16));
        req.setItems(List.of(items));
        return req;
    }

    private PurReturnSaveReq.Item item(Long materialId, String qty) {
        PurReturnSaveReq.Item item = new PurReturnSaveReq.Item();
        item.setMaterialId(materialId);
        item.setQty(new BigDecimal(qty));
        item.setPrice(new BigDecimal("50"));
        return item;
    }

    private PurReturnEntity draftDoc() {
        PurReturnEntity doc = new PurReturnEntity();
        doc.setId(5L);
        doc.setDocNo("PR-20261016-0001");
        doc.setSupplierId(4L);
        doc.setWarehouseId(1L);
        doc.setStatus("draft");
        return doc;
    }

    private PurReturnItemEntity itemRow(String qty, String batchNo) {
        PurReturnItemEntity row = new PurReturnItemEntity();
        row.setId(71L);
        row.setReturnId(5L);
        row.setLineNo(1);
        row.setMaterialId(7L);
        row.setQty(new BigDecimal(qty));
        row.setBatchNo(batchNo);
        return row;
    }

    @Test
    @DisplayName("建单：草稿 + 单号 PR + 明细落库")
    void createDraft() {
        Long id = service.create(req(item(7L, "3")));

        assertEquals(61L, id);
        org.mockito.ArgumentCaptor<PurReturnEntity> cap =
                org.mockito.ArgumentCaptor.forClass(PurReturnEntity.class);
        verify(returnMapper).insert(cap.capture());
        assertEquals("draft", cap.getValue().getStatus());
        assertEquals("PR-20261016-0001", cap.getValue().getDocNo());
        verify(itemMapper).insert(any(PurReturnItemEntity.class));
    }

    @Test
    @DisplayName("过账：退货出库（含批次）")
    void postStockOut() {
        PurReturnEntity doc = draftDoc();
        when(returnMapper.selectById(5L)).thenReturn(doc);
        when(itemMapper.selectList(any())).thenReturn(List.of(itemRow("3", "B09")));

        service.post(5L, 9L);

        verify(inventoryService).stockOut(1L, 7L, new BigDecimal("3"), "B09",
                "pur_return", 5L, 9L);
        assertEquals("posted", doc.getStatus());
        verify(returnMapper).updateById(doc);
    }

    @Test
    @DisplayName("现存量不足：409 透传，状态保持草稿")
    void postInsufficientStockPropagates() {
        PurReturnEntity doc = draftDoc();
        when(returnMapper.selectById(5L)).thenReturn(doc);
        when(itemMapper.selectList(any())).thenReturn(List.of(itemRow("3", null)));
        when(inventoryService.stockOut(any(), any(), any(), any(), any(), any(), any()))
                .thenThrow(new BizException(409, "现存量不足"));

        BizException e = assertThrows(BizException.class, () -> service.post(5L, 9L));
        assertEquals(409, e.getCode());
        assertEquals("draft", doc.getStatus());
        verify(returnMapper, never()).updateById(any(PurReturnEntity.class));
    }

    @Test
    @DisplayName("非草稿过账拒绝（400）")
    void postNonDraftRejected() {
        PurReturnEntity doc = draftDoc();
        doc.setStatus("posted");
        when(returnMapper.selectById(5L)).thenReturn(doc);

        BizException e = assertThrows(BizException.class, () -> service.post(5L, 9L));
        assertEquals(400, e.getCode());
        verify(inventoryService, never()).stockOut(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("已过账不可删（400）")
    void deletePostedRejected() {
        PurReturnEntity doc = draftDoc();
        doc.setStatus("posted");
        when(returnMapper.selectById(5L)).thenReturn(doc);

        BizException e = assertThrows(BizException.class, () -> service.delete(5L));
        assertEquals(400, e.getCode());
        verify(returnMapper, never()).deleteById(any(Long.class));
    }

    @Test
    @DisplayName("单据不存在 404")
    void notFound() {
        when(returnMapper.selectById(99L)).thenReturn(null);
        BizException e = assertThrows(BizException.class, () -> service.require(99L));
        assertEquals(404, e.getCode());
    }
}
