package com.aierp.module.inventory;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.inventory.dto.TransferSaveReq;
import com.aierp.module.inventory.entity.InvTransferEntity;
import com.aierp.module.inventory.entity.InvTransferItemEntity;
import com.aierp.module.inventory.mapper.InvTransferItemMapper;
import com.aierp.module.inventory.mapper.InvTransferMapper;
import com.aierp.module.inventory.service.InventoryService;
import com.aierp.module.inventory.service.TransferService;
import com.aierp.module.system.service.CustomFieldService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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
 * 库存调拨：草稿 → 过账（源仓出库 → 目标仓入库，成本按源仓移动平均结转）
 */
class TransferServiceTest {

    private InvTransferMapper transferMapper;
    private InvTransferItemMapper itemMapper;
    private InventoryService inventoryService;
    private DocNoGenerator docNoGenerator;
    private EventPublisher eventPublisher;
    private CustomFieldService customFieldService;
    private TransferService service;

    @BeforeEach
    void setUp() {
        transferMapper = Mockito.mock(InvTransferMapper.class);
        itemMapper = Mockito.mock(InvTransferItemMapper.class);
        inventoryService = Mockito.mock(InventoryService.class);
        docNoGenerator = Mockito.mock(DocNoGenerator.class);
        eventPublisher = Mockito.mock(EventPublisher.class);
        customFieldService = Mockito.mock(CustomFieldService.class);
        service = new TransferService(transferMapper, itemMapper, inventoryService,
                docNoGenerator, eventPublisher, customFieldService);

        when(docNoGenerator.next("TR")).thenReturn("TR-20261016-0001");
        when(customFieldService.validateAndNormalizeExt(eq("inv_transfer"), any())).thenReturn(Map.of());
        when(customFieldService.serializeExt(any())).thenReturn("{}");
        when(transferMapper.insert(any(InvTransferEntity.class))).thenAnswer(inv -> {
            inv.getArgument(0, InvTransferEntity.class).setId(11L);
            return 1;
        });
    }

    private TransferSaveReq req(Long from, Long to, TransferSaveReq.Item... items) {
        TransferSaveReq req = new TransferSaveReq();
        req.setFromWarehouseId(from);
        req.setToWarehouseId(to);
        req.setTransferDate(LocalDate.of(2026, 10, 16));
        req.setItems(List.of(items));
        return req;
    }

    private TransferSaveReq.Item item(Long materialId, String qty, String batchNo) {
        TransferSaveReq.Item item = new TransferSaveReq.Item();
        item.setMaterialId(materialId);
        item.setQty(new BigDecimal(qty));
        item.setBatchNo(batchNo);
        return item;
    }

    private InvTransferEntity draftDoc() {
        InvTransferEntity doc = new InvTransferEntity();
        doc.setId(5L);
        doc.setDocNo("TR-20261016-0001");
        doc.setFromWarehouseId(1L);
        doc.setToWarehouseId(2L);
        doc.setStatus("draft");
        return doc;
    }

    private InvTransferItemEntity itemRow(Long materialId, String qty, String batchNo) {
        InvTransferItemEntity row = new InvTransferItemEntity();
        row.setId(100L + materialId);
        row.setTransferId(5L);
        row.setLineNo(1);
        row.setMaterialId(materialId);
        row.setQty(new BigDecimal(qty));
        row.setBatchNo(batchNo);
        return row;
    }

    @Test
    @DisplayName("建单：草稿 + 单号 TR + 明细逐行落库")
    void createDraft() {
        Long id = service.create(req(1L, 2L, item(7L, "10", "B01"), item(8L, "5", null)));

        assertEquals(11L, id);
        ArgumentCaptor<InvTransferEntity> docCap = ArgumentCaptor.forClass(InvTransferEntity.class);
        verify(transferMapper).insert(docCap.capture());
        assertEquals("draft", docCap.getValue().getStatus());
        assertEquals("TR-20261016-0001", docCap.getValue().getDocNo());
        verify(itemMapper, times(2)).insert(any(InvTransferItemEntity.class));
    }

    @Test
    @DisplayName("调出仓与调入仓相同拒绝（400）")
    void sameWarehouseRejected() {
        BizException e = assertThrows(BizException.class,
                () -> service.create(req(1L, 1L, item(7L, "10", null))));
        assertEquals(400, e.getCode());
        verify(transferMapper, never()).insert(any(InvTransferEntity.class));
    }

    @Test
    @DisplayName("过账：源仓出库→目标仓入库，成本结转写入明细，状态 posted")
    void postTransfersWithCost() {
        InvTransferEntity doc = draftDoc();
        InvTransferItemEntity row = itemRow(7L, "10", "B01");
        when(transferMapper.selectById(5L)).thenReturn(doc);
        when(itemMapper.selectList(any())).thenReturn(List.of(row));
        when(inventoryService.stockOut(1L, 7L, new BigDecimal("10"), "B01",
                "transfer_out", 5L, 9L)).thenReturn(new BigDecimal("55.0000"));

        service.post(5L, 9L);

        verify(inventoryService).stockOut(1L, 7L, new BigDecimal("10"), "B01",
                "transfer_out", 5L, 9L);
        verify(inventoryService).stockIn(2L, 7L, new BigDecimal("10"), new BigDecimal("55.0000"),
                "B01", "transfer_in", 5L, 9L);
        assertEquals(0, new BigDecimal("55.0000").compareTo(row.getUnitCost()));
        assertEquals(0, new BigDecimal("550.00").compareTo(row.getAmount()));
        assertEquals("posted", doc.getStatus());
        verify(transferMapper).updateById(doc);
    }

    @Test
    @DisplayName("非草稿过账拒绝（400）")
    void postNonDraftRejected() {
        InvTransferEntity doc = draftDoc();
        doc.setStatus("posted");
        when(transferMapper.selectById(5L)).thenReturn(doc);

        BizException e = assertThrows(BizException.class, () -> service.post(5L, 9L));
        assertEquals(400, e.getCode());
        verify(inventoryService, never()).stockOut(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("无明细过账拒绝（400）")
    void postEmptyItemsRejected() {
        when(transferMapper.selectById(5L)).thenReturn(draftDoc());
        when(itemMapper.selectList(any())).thenReturn(List.of());

        BizException e = assertThrows(BizException.class, () -> service.post(5L, 9L));
        assertEquals(400, e.getCode());
    }

    @Test
    @DisplayName("草稿可删（单据+明细）")
    void deleteDraft() {
        when(transferMapper.selectById(5L)).thenReturn(draftDoc());

        service.delete(5L);

        verify(transferMapper).deleteById(5L);
        verify(itemMapper).delete(any());
    }

    @Test
    @DisplayName("已过账不可删（400）")
    void deletePostedRejected() {
        InvTransferEntity doc = draftDoc();
        doc.setStatus("posted");
        when(transferMapper.selectById(5L)).thenReturn(doc);

        BizException e = assertThrows(BizException.class, () -> service.delete(5L));
        assertEquals(400, e.getCode());
        verify(transferMapper, never()).deleteById(any(Long.class));
    }

    @Test
    @DisplayName("单据不存在 404")
    void notFound() {
        when(transferMapper.selectById(99L)).thenReturn(null);
        BizException e = assertThrows(BizException.class, () -> service.require(99L));
        assertEquals(404, e.getCode());
    }
}
