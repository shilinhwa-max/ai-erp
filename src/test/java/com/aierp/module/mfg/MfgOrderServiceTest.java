package com.aierp.module.mfg;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.mfg.dto.MfgOrderSaveReq;
import com.aierp.module.mfg.entity.MfgBomEntity;
import com.aierp.module.mfg.entity.MfgBomItemEntity;
import com.aierp.module.mfg.entity.MfgOrderEntity;
import com.aierp.module.mfg.entity.MfgOrderMaterialEntity;
import com.aierp.module.mfg.mapper.MfgOrderMapper;
import com.aierp.module.mfg.mapper.MfgOrderMaterialMapper;
import com.aierp.module.mfg.service.BomService;
import com.aierp.module.mfg.service.MfgOrderService;
import com.aierp.module.system.service.CustomFieldService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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

/** 生产订单：BOM 展开用量、下达/关闭/取消状态机 */
class MfgOrderServiceTest {

    private MfgOrderMapper orderMapper;
    private MfgOrderMaterialMapper materialMapper;
    private BomService bomService;
    private MfgOrderService service;

    @BeforeEach
    void setUp() {
        orderMapper = Mockito.mock(MfgOrderMapper.class);
        materialMapper = Mockito.mock(MfgOrderMaterialMapper.class);
        bomService = Mockito.mock(BomService.class);
        DocNoGenerator docNoGenerator = Mockito.mock(DocNoGenerator.class);
        EventPublisher eventPublisher = Mockito.mock(EventPublisher.class);
        CustomFieldService customFieldService = Mockito.mock(CustomFieldService.class);
        when(docNoGenerator.next("MO")).thenReturn("MO-20261019-0001");
        when(customFieldService.validateAndNormalizeExt(eq("mfg_order"), any())).thenReturn(Map.of());
        when(customFieldService.serializeExt(any())).thenReturn("{}");
        service = new MfgOrderService(orderMapper, materialMapper, bomService,
                docNoGenerator, eventPublisher, customFieldService);
    }

    private MfgOrderSaveReq req(String planQty) {
        MfgOrderSaveReq req = new MfgOrderSaveReq();
        req.setMaterialId(1L);
        req.setPlanQty(new BigDecimal(planQty));
        req.setWarehouseId(10L);
        req.setTargetWarehouseId(20L);
        return req;
    }

    @Test
    @DisplayName("无启用 BOM → 400")
    void createWithoutBomRejected() {
        when(bomService.enabledBom(1L)).thenReturn(null);
        BizException e = assertThrows(BizException.class, () -> service.create(req("10")));
        assertEquals(400, e.getCode());
        assertTrue(e.getMessage().contains("BOM"));
        verify(orderMapper, never()).insert(any(MfgOrderEntity.class));
    }

    @Test
    @DisplayName("按 BOM 展开用料：计划量/基准产出×单位用量×(1+损耗)")
    void createExpandsBom() {
        MfgBomEntity bom = new MfgBomEntity();
        bom.setId(7L);
        bom.setMaterialId(1L);
        bom.setBaseQty(new BigDecimal("2"));
        bom.setStatus("enabled");
        when(bomService.enabledBom(1L)).thenReturn(bom);
        MfgBomItemEntity item = new MfgBomItemEntity();
        item.setComponentId(2L);
        item.setQtyPer(new BigDecimal("3"));
        item.setLossRate(new BigDecimal("10"));
        when(bomService.directComponents(7L)).thenReturn(List.of(item));
        when(orderMapper.insert(any(MfgOrderEntity.class))).thenAnswer(inv -> {
            inv.getArgument(0, MfgOrderEntity.class).setId(33L);
            return 1;
        });

        Long id = service.create(req("10"));
        assertEquals(33L, id);

        ArgumentCaptor<MfgOrderMaterialEntity> cap = ArgumentCaptor.forClass(MfgOrderMaterialEntity.class);
        verify(materialMapper).insert(cap.capture());
        // 10/2*3*1.1 = 16.5
        assertEquals(0, new BigDecimal("16.5").compareTo(cap.getValue().getRequiredQty()));
        assertEquals(0, BigDecimal.ZERO.compareTo(cap.getValue().getIssuedQty()));
    }

    @Test
    @DisplayName("仅草稿可下达；已下达再下达 → 400")
    void releaseOnlyDraft() {
        MfgOrderEntity order = new MfgOrderEntity();
        order.setId(1L);
        order.setStatus("released");
        order.setPlanQty(BigDecimal.TEN);
        when(orderMapper.selectById(1L)).thenReturn(order);
        BizException e = assertThrows(BizException.class, () -> service.release(1L));
        assertEquals(400, e.getCode());
    }

    @Test
    @DisplayName("草稿下达成功")
    void releaseDraft() {
        MfgOrderEntity order = new MfgOrderEntity();
        order.setId(1L);
        order.setStatus("draft");
        order.setDocNo("MO-1");
        order.setPlanQty(BigDecimal.TEN);
        when(orderMapper.selectById(1L)).thenReturn(order);
        when(materialMapper.selectList(any())).thenReturn(List.of(new MfgOrderMaterialEntity()));
        service.release(1L);
        assertEquals("released", order.getStatus());
        verify(orderMapper).updateById(order);
    }

    @Test
    @DisplayName("已投产订单不能取消")
    void cancelInProgressRejected() {
        MfgOrderEntity order = new MfgOrderEntity();
        order.setId(1L);
        order.setStatus("in_progress");
        when(orderMapper.selectById(1L)).thenReturn(order);
        BizException e = assertThrows(BizException.class, () -> service.cancel(1L));
        assertEquals(400, e.getCode());
    }

    @Test
    @DisplayName("完工量达到计划 → completed；部分完工 → in_progress")
    void refreshStatus() {
        MfgOrderEntity order = new MfgOrderEntity();
        order.setId(1L);
        order.setStatus("released");
        order.setPlanQty(new BigDecimal("10"));
        order.setCompletedQty(new BigDecimal("4"));
        when(orderMapper.selectById(1L)).thenReturn(order);
        service.refreshStatus(1L);
        assertEquals("in_progress", order.getStatus());

        order.setCompletedQty(new BigDecimal("10"));
        service.refreshStatus(1L);
        assertEquals("completed", order.getStatus());
    }

    @Test
    @DisplayName("累计材料成本 = (领料 - 退料) × 领料单价")
    void materialCost() {
        MfgOrderMaterialEntity a = new MfgOrderMaterialEntity();
        a.setIssuedQty(new BigDecimal("10"));
        a.setReturnedQty(new BigDecimal("2"));
        a.setUnitCost(new BigDecimal("5"));
        MfgOrderMaterialEntity b = new MfgOrderMaterialEntity();
        b.setIssuedQty(new BigDecimal("3"));
        b.setReturnedQty(BigDecimal.ZERO);
        b.setUnitCost(new BigDecimal("2.5"));
        when(materialMapper.selectList(any())).thenReturn(List.of(a, b));
        assertEquals(0, new BigDecimal("47.50").compareTo(service.materialCost(1L)));
    }
}
