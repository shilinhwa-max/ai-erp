package com.aierp.module.purchase;

import com.aierp.common.exception.BizException;
import com.aierp.common.doc.DocStateMachine;
import com.aierp.common.security.AuthUser;
import com.aierp.common.security.DataScopeHelper;
import com.aierp.module.purchase.entity.PurOrderEntity;
import com.aierp.module.purchase.entity.PurOrderItemEntity;
import com.aierp.module.purchase.entity.PurReceiptEntity;
import com.aierp.module.purchase.entity.PurReceiptItemEntity;
import com.aierp.module.purchase.mapper.PurOrderMapper;
import com.aierp.module.purchase.mapper.PurOrderItemMapper;
import com.aierp.module.purchase.mapper.PurReceiptMapper;
import com.aierp.module.purchase.mapper.PurReceiptItemMapper;
import com.aierp.module.purchase.service.PurchaseService;
import com.aierp.module.system.service.CustomFieldService;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PurchaseServiceDataScopeTest {

    static {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, PurOrderEntity.class);
        TableInfoHelper.initTableInfo(assistant, PurReceiptEntity.class);
        TableInfoHelper.initTableInfo(assistant, PurOrderItemEntity.class);
        TableInfoHelper.initTableInfo(assistant, PurReceiptItemEntity.class);
    }

    private PurOrderMapper orderMapper;
    private PurOrderItemMapper orderItemMapper;
    private PurReceiptMapper receiptMapper;
    private PurReceiptItemMapper receiptItemMapper;
    private com.aierp.module.inventory.service.InventoryService inventoryService;
    private DataScopeHelper dataScopeHelper;
    private PurchaseService service;

    @BeforeEach
    void setUp() {
        orderMapper = mock(PurOrderMapper.class);
        orderItemMapper = mock(PurOrderItemMapper.class);
        receiptMapper = mock(PurReceiptMapper.class);
        receiptItemMapper = mock(PurReceiptItemMapper.class);
        inventoryService = mock(com.aierp.module.inventory.service.InventoryService.class);
        dataScopeHelper = mock(DataScopeHelper.class);
        service = new PurchaseService(orderMapper, orderItemMapper,
                receiptMapper, receiptItemMapper,
                mock(com.aierp.module.base.mapper.MaterialMapper.class),
                inventoryService,
                mock(com.aierp.common.doc.DocNoGenerator.class), mock(com.aierp.common.doc.EventPublisher.class),
                dataScopeHelper, mock(com.aierp.module.finance.service.FinanceService.class),
                mock(CustomFieldService.class));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new AuthUser(9L, "buyer", List.of()), null, List.of()));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void orderLookupAndStateChangeAreRestrictedToCurrentUserScope() {
        when(dataScopeHelper.resolve(9L)).thenReturn(new DataScopeHelper.DataScope(3, 9L, 4L));
        when(orderMapper.selectOne(any())).thenReturn(null);

        BizException error = assertThrows(BizException.class, () -> service.getOrder(77L));

        assertEquals(404, error.getCode());
        ArgumentCaptor<Wrapper<PurOrderEntity>> query = ArgumentCaptor.forClass(Wrapper.class);
        verify(orderMapper).selectOne(query.capture());
        assertTrue(query.getValue().getSqlSegment().contains("create_by ="));

        assertThrows(BizException.class, () -> service.transition(77L, "approved", 9L));
        verify(orderMapper, never()).updateById(any(PurOrderEntity.class));
    }

    @Test
    void receiptListIsLimitedByVisibleParentOrdersAndMissingDepartmentFailsClosed() {
        when(dataScopeHelper.resolve(9L)).thenReturn(new DataScopeHelper.DataScope(2, 9L, 4L));
        when(receiptMapper.selectPage(any(Page.class), any())).thenReturn(new Page<>(1, 20));

        service.pageReceipts(1, 20, null);

        ArgumentCaptor<Wrapper<PurReceiptEntity>> query = ArgumentCaptor.forClass(Wrapper.class);
        verify(receiptMapper).selectPage(any(Page.class), query.capture());
        assertTrue(query.getValue().getSqlSegment().contains("order_id IN (SELECT id FROM pur_order"));
        assertTrue(query.getValue().getSqlSegment().contains("dept_id = 4"));

        when(dataScopeHelper.resolve(9L)).thenReturn(new DataScopeHelper.DataScope(2, 9L, null));
        service.pageReceipts(1, 20, null);
        verify(receiptMapper, org.mockito.Mockito.times(2)).selectPage(any(Page.class), any());
        ArgumentCaptor<Wrapper<PurReceiptEntity>> allQueries = ArgumentCaptor.forClass(Wrapper.class);
        verify(receiptMapper, org.mockito.Mockito.times(2)).selectPage(any(Page.class), allQueries.capture());
        assertTrue(allQueries.getAllValues().get(1).getSqlSegment().contains("1 = 0"));
    }

    @Test
    void receiptDetailRequiresAccessToItsParentOrder() {
        when(dataScopeHelper.resolve(9L)).thenReturn(new DataScopeHelper.DataScope(3, 9L, 4L));
        when(receiptMapper.selectOne(any())).thenReturn(null);

        BizException error = assertThrows(BizException.class, () -> service.getReceipt(88L));

        assertEquals(404, error.getCode());
        ArgumentCaptor<Wrapper<PurReceiptEntity>> query = ArgumentCaptor.forClass(Wrapper.class);
        verify(receiptMapper).selectOne(query.capture());
        assertTrue(query.getValue().getSqlSegment().contains("order_id IN (SELECT id FROM pur_order"));
        assertTrue(query.getValue().getSqlSegment().contains("create_by = 9"));
    }

    @Test
    void receiptPostingRejectsCumulativeQuantityAboveOrderRemainder() {
        PurReceiptEntity receipt = new PurReceiptEntity();
        receipt.setId(88L);
        receipt.setOrderId(77L);
        receipt.setStatus(DocStateMachine.APPROVED);
        receipt.setWarehouseId(3L);
        PurOrderEntity order = new PurOrderEntity();
        order.setId(77L);
        order.setCreateBy(9L);
        when(receiptMapper.selectOne(any())).thenReturn(receipt);
        when(orderMapper.selectOne(any())).thenReturn(order);
        when(dataScopeHelper.resolve(9L)).thenReturn(new DataScopeHelper.DataScope(1, 9L, 4L));
        PurReceiptItemEntity item = new PurReceiptItemEntity();
        item.setOrderItemId(22L);
        item.setMaterialId(5L);
        item.setQty(new java.math.BigDecimal("3"));
        item.setPrice(new java.math.BigDecimal("10"));
        when(receiptItemMapper.selectList(any())).thenReturn(List.of(item));
        PurOrderItemEntity orderItem = new PurOrderItemEntity();
        orderItem.setId(22L);
        orderItem.setQty(new java.math.BigDecimal("10"));
        orderItem.setQtyReceived(new java.math.BigDecimal("8"));
        when(orderItemMapper.selectOne(any())).thenReturn(orderItem);

        BizException error = assertThrows(BizException.class, () -> service.postReceipt(88L, 9L));

        assertEquals(409, error.getCode());
        verify(inventoryService, never()).stockIn(any(), any(), any(), any(), any(), any(), any());
        verify(receiptMapper, never()).updateById(any(PurReceiptEntity.class));
    }
}
