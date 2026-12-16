package com.aierp.module.inventory;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.inventory.dto.StocktakeSaveReq;
import com.aierp.module.inventory.entity.InvStockEntity;
import com.aierp.module.inventory.entity.InvStocktakeEntity;
import com.aierp.module.inventory.entity.InvStocktakeItemEntity;
import com.aierp.module.inventory.mapper.InvStocktakeItemMapper;
import com.aierp.module.inventory.mapper.InvStocktakeMapper;
import com.aierp.module.inventory.service.InventoryService;
import com.aierp.module.inventory.service.StocktakeService;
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
 * 库存盘点：建单快照账面数 → 过账按差异调整
 */
class StocktakeServiceTest {

    private InvStocktakeMapper stocktakeMapper;
    private InvStocktakeItemMapper itemMapper;
    private InventoryService inventoryService;
    private DocNoGenerator docNoGenerator;
    private EventPublisher eventPublisher;
    private CustomFieldService customFieldService;
    private StocktakeService service;

    @BeforeEach
    void setUp() {
        stocktakeMapper = Mockito.mock(InvStocktakeMapper.class);
        itemMapper = Mockito.mock(InvStocktakeItemMapper.class);
        inventoryService = Mockito.mock(InventoryService.class);
        docNoGenerator = Mockito.mock(DocNoGenerator.class);
        eventPublisher = Mockito.mock(EventPublisher.class);
        customFieldService = Mockito.mock(CustomFieldService.class);
        service = new StocktakeService(stocktakeMapper, itemMapper, inventoryService,
                docNoGenerator, eventPublisher, customFieldService);

        when(docNoGenerator.next("ST")).thenReturn("ST-20261016-0001");
        when(customFieldService.validateAndNormalizeExt(eq("inv_stocktake"), any())).thenReturn(Map.of());
        when(customFieldService.serializeExt(any())).thenReturn("{}");
        when(stocktakeMapper.insert(any(InvStocktakeEntity.class))).thenAnswer(inv -> {
            inv.getArgument(0, InvStocktakeEntity.class).setId(21L);
            return 1;
        });
    }

    private StocktakeSaveReq req(StocktakeSaveReq.Item... items) {
        StocktakeSaveReq req = new StocktakeSaveReq();
        req.setWarehouseId(1L);
        req.setStocktakeDate(LocalDate.of(2026, 10, 16));
        req.setItems(List.of(items));
        return req;
    }

    private StocktakeSaveReq.Item item(Long materialId, String actualQty) {
        StocktakeSaveReq.Item item = new StocktakeSaveReq.Item();
        item.setMaterialId(materialId);
        item.setActualQty(new BigDecimal(actualQty));
        return item;
    }

    private InvStockEntity stock(String qty, String avgCost) {
        InvStockEntity s = new InvStockEntity();
        s.setId(1L);
        s.setWarehouseId(1L);
        s.setMaterialId(7L);
        s.setQty(new BigDecimal(qty));
        s.setAvgCost(new BigDecimal(avgCost));
        return s;
    }

    private InvStocktakeEntity draftDoc() {
        InvStocktakeEntity doc = new InvStocktakeEntity();
        doc.setId(5L);
        doc.setDocNo("ST-20261016-0001");
        doc.setWarehouseId(1L);
        doc.setStatus("draft");
        return doc;
    }

    private InvStocktakeItemEntity itemRow(String bookQty, String actualQty) {
        InvStocktakeItemEntity row = new InvStocktakeItemEntity();
        row.setId(31L);
        row.setStocktakeId(5L);
        row.setLineNo(1);
        row.setMaterialId(7L);
        row.setBookQty(new BigDecimal(bookQty));
        row.setActualQty(new BigDecimal(actualQty));
        return row;
    }

    @Test
    @DisplayName("建单：账面数取当前库存快照")
    void createSnapshotsBookQty() {
        when(inventoryService.getStock(1L, 7L)).thenReturn(stock("30", "8"));

        Long id = service.create(req(item(7L, "28")));

        assertEquals(21L, id);
        org.mockito.ArgumentCaptor<InvStocktakeItemEntity> cap =
                org.mockito.ArgumentCaptor.forClass(InvStocktakeItemEntity.class);
        verify(itemMapper).insert(cap.capture());
        assertEquals(0, new BigDecimal("30").compareTo(cap.getValue().getBookQty()));
        assertEquals(0, new BigDecimal("28").compareTo(cap.getValue().getActualQty()));
    }

    @Test
    @DisplayName("无库存记录时账面数快照为 0")
    void createSnapshotZeroWhenNoStock() {
        when(inventoryService.getStock(1L, 7L)).thenReturn(null);
        service.create(req(item(7L, "5")));

        org.mockito.ArgumentCaptor<InvStocktakeItemEntity> cap =
                org.mockito.ArgumentCaptor.forClass(InvStocktakeItemEntity.class);
        verify(itemMapper).insert(cap.capture());
        assertEquals(0, BigDecimal.ZERO.compareTo(cap.getValue().getBookQty()));
    }

    @Test
    @DisplayName("过账盘盈：按当前移动平均入库差额，diff 写入")
    void postGainStockIn() {
        InvStocktakeEntity doc = draftDoc();
        when(stocktakeMapper.selectById(5L)).thenReturn(doc);
        InvStocktakeItemEntity row = itemRow("10", "12");
        when(itemMapper.selectList(any())).thenReturn(List.of(row));
        when(inventoryService.getStock(1L, 7L)).thenReturn(stock("10", "8"));

        service.post(5L, 9L);

        verify(inventoryService).stockIn(1L, 7L, new BigDecimal("2"), new BigDecimal("8"),
                null, "stocktake", 5L, 9L);
        verify(inventoryService, never()).stockOut(any(), any(), any(), any(), any(), any(), any());
        assertEquals(0, new BigDecimal("2").compareTo(row.getDiffQty()));
        assertEquals("posted", doc.getStatus());
    }

    @Test
    @DisplayName("过账盘亏：按差额出库（负 diff）")
    void postLossStockOut() {
        InvStocktakeEntity doc = draftDoc();
        when(stocktakeMapper.selectById(5L)).thenReturn(doc);
        InvStocktakeItemEntity row = itemRow("10", "7");
        when(itemMapper.selectList(any())).thenReturn(List.of(row));

        service.post(5L, 9L);

        verify(inventoryService).stockOut(1L, 7L, new BigDecimal("3"), null,
                "stocktake", 5L, 9L);
        verify(inventoryService, never()).stockIn(any(), any(), any(), any(), any(), any(), any(), any());
        assertEquals(0, new BigDecimal("-3").compareTo(row.getDiffQty()));
        assertEquals("posted", doc.getStatus());
    }

    @Test
    @DisplayName("无差异不产生库存变动")
    void postNoDiffNoMovement() {
        when(stocktakeMapper.selectById(5L)).thenReturn(draftDoc());
        when(itemMapper.selectList(any())).thenReturn(List.of(itemRow("10", "10")));

        service.post(5L, 9L);

        verify(inventoryService, never()).stockIn(any(), any(), any(), any(), any(), any(), any(), any());
        verify(inventoryService, never()).stockOut(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("已过账不可删（400）")
    void deletePostedRejected() {
        InvStocktakeEntity doc = draftDoc();
        doc.setStatus("posted");
        when(stocktakeMapper.selectById(5L)).thenReturn(doc);

        BizException e = assertThrows(BizException.class, () -> service.delete(5L));
        assertEquals(400, e.getCode());
        verify(stocktakeMapper, never()).deleteById(any(Long.class));
    }
}
