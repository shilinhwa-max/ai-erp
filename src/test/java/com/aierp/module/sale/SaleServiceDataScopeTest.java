package com.aierp.module.sale;

import com.aierp.common.exception.BizException;
import com.aierp.common.doc.DocStateMachine;
import com.aierp.common.security.AuthUser;
import com.aierp.common.security.DataScopeHelper;
import com.aierp.module.sale.entity.SalDeliveryItemEntity;
import com.aierp.module.sale.entity.SalDeliveryEntity;
import com.aierp.module.sale.entity.SalOrderItemEntity;
import com.aierp.module.sale.entity.SalOrderEntity;
import com.aierp.module.sale.mapper.SalDeliveryMapper;
import com.aierp.module.sale.mapper.SalDeliveryItemMapper;
import com.aierp.module.sale.mapper.SalOrderMapper;
import com.aierp.module.sale.mapper.SalOrderItemMapper;
import com.aierp.module.sale.service.SaleService;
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

class SaleServiceDataScopeTest {

    static {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, SalOrderEntity.class);
        TableInfoHelper.initTableInfo(assistant, SalDeliveryEntity.class);
        TableInfoHelper.initTableInfo(assistant, SalOrderItemEntity.class);
        TableInfoHelper.initTableInfo(assistant, SalDeliveryItemEntity.class);
    }

    private SalOrderMapper orderMapper;
    private SalOrderItemMapper orderItemMapper;
    private SalDeliveryMapper deliveryMapper;
    private SalDeliveryItemMapper deliveryItemMapper;
    private com.aierp.module.inventory.service.InventoryService inventoryService;
    private DataScopeHelper dataScopeHelper;
    private SaleService service;

    @BeforeEach
    void setUp() {
        orderMapper = mock(SalOrderMapper.class);
        orderItemMapper = mock(SalOrderItemMapper.class);
        deliveryMapper = mock(SalDeliveryMapper.class);
        deliveryItemMapper = mock(SalDeliveryItemMapper.class);
        inventoryService = mock(com.aierp.module.inventory.service.InventoryService.class);
        dataScopeHelper = mock(DataScopeHelper.class);
        service = new SaleService(orderMapper, orderItemMapper,
                deliveryMapper, deliveryItemMapper,
                inventoryService,
                mock(com.aierp.common.doc.DocNoGenerator.class), mock(com.aierp.common.doc.EventPublisher.class),
                dataScopeHelper, mock(com.aierp.module.finance.service.FinanceService.class),
                mock(CustomFieldService.class));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new AuthUser(9L, "seller", List.of()), null, List.of()));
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
        ArgumentCaptor<Wrapper<SalOrderEntity>> query = ArgumentCaptor.forClass(Wrapper.class);
        verify(orderMapper).selectOne(query.capture());
        assertTrue(query.getValue().getSqlSegment().contains("create_by ="));

        assertThrows(BizException.class, () -> service.transition(77L, "approved", 9L));
        verify(orderMapper, never()).updateById(any(SalOrderEntity.class));
    }

    @Test
    void deliveryListIsLimitedByVisibleParentOrders() {
        when(dataScopeHelper.resolve(9L)).thenReturn(new DataScopeHelper.DataScope(2, 9L, 4L));
        when(deliveryMapper.selectPage(any(Page.class), any())).thenReturn(new Page<>(1, 20));

        service.pageDeliveries(1, 20, null);

        ArgumentCaptor<Wrapper<SalDeliveryEntity>> query = ArgumentCaptor.forClass(Wrapper.class);
        verify(deliveryMapper).selectPage(any(Page.class), query.capture());
        assertTrue(query.getValue().getSqlSegment().contains("order_id IN (SELECT id FROM sal_order"));
        assertTrue(query.getValue().getSqlSegment().contains("dept_id = 4"));
    }

    @Test
    void deliveryDetailRequiresAccessToItsParentOrder() {
        when(dataScopeHelper.resolve(9L)).thenReturn(new DataScopeHelper.DataScope(3, 9L, 4L));
        when(deliveryMapper.selectOne(any())).thenReturn(null);

        BizException error = assertThrows(BizException.class, () -> service.getDelivery(88L));

        assertEquals(404, error.getCode());
        ArgumentCaptor<Wrapper<SalDeliveryEntity>> query = ArgumentCaptor.forClass(Wrapper.class);
        verify(deliveryMapper).selectOne(query.capture());
        assertTrue(query.getValue().getSqlSegment().contains("order_id IN (SELECT id FROM sal_order"));
        assertTrue(query.getValue().getSqlSegment().contains("create_by = 9"));
    }

    @Test
    void deliveryPostingRejectsCumulativeQuantityAboveOrderRemainder() {
        SalDeliveryEntity delivery = new SalDeliveryEntity();
        delivery.setId(88L);
        delivery.setOrderId(77L);
        delivery.setStatus(DocStateMachine.APPROVED);
        delivery.setWarehouseId(3L);
        SalOrderEntity order = new SalOrderEntity();
        order.setId(77L);
        order.setCreateBy(9L);
        when(deliveryMapper.selectOne(any())).thenReturn(delivery);
        when(orderMapper.selectOne(any())).thenReturn(order);
        when(dataScopeHelper.resolve(9L)).thenReturn(new DataScopeHelper.DataScope(1, 9L, 4L));
        SalDeliveryItemEntity item = new SalDeliveryItemEntity();
        item.setOrderItemId(22L);
        item.setMaterialId(5L);
        item.setQty(new java.math.BigDecimal("3"));
        when(deliveryItemMapper.selectList(any())).thenReturn(List.of(item));
        SalOrderItemEntity orderItem = new SalOrderItemEntity();
        orderItem.setId(22L);
        orderItem.setQty(new java.math.BigDecimal("10"));
        orderItem.setQtyDelivered(new java.math.BigDecimal("8"));
        when(orderItemMapper.selectOne(any())).thenReturn(orderItem);

        BizException error = assertThrows(BizException.class, () -> service.postDelivery(88L, 9L));

        assertEquals(409, error.getCode());
        verify(inventoryService, never()).stockOut(any(), any(), any(), any(), any(), any());
        verify(deliveryMapper, never()).updateById(any(SalDeliveryEntity.class));
    }
}
