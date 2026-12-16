package com.aierp.module.inventory.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.base.entity.MaterialEntity;
import com.aierp.module.base.mapper.MaterialMapper;
import com.aierp.module.inventory.entity.InvMovementEntity;
import com.aierp.module.inventory.entity.InvStockEntity;
import com.aierp.module.inventory.mapper.InvMovementMapper;
import com.aierp.module.inventory.mapper.InvStockMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 库存核心：移动平均成本 + 流水与余额一致性（R-07 / 流程文件 §4 步骤 1.3）
 */
@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    private static final Long WH = 1L;
    private static final Long MAT = 1L;
    private static final Long OP = 1L;

    @Mock
    private InvStockMapper stockMapper;
    @Mock
    private InvMovementMapper movementMapper;
    @Mock
    private MaterialMapper materialMapper;

    private InventoryService service;
    private InvStockEntity stock;
    private final List<InvMovementEntity> movements = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new InventoryService(stockMapper, movementMapper, materialMapper);
        stock = new InvStockEntity();
        stock.setId(1L);
        stock.setWarehouseId(WH);
        stock.setMaterialId(MAT);
        stock.setQty(BigDecimal.ZERO);
        stock.setAvgCost(BigDecimal.ZERO);

        org.mockito.Mockito.lenient().when(stockMapper.selectOne(any())).thenAnswer(inv -> stock);
        org.mockito.Mockito.lenient().when(stockMapper.updateById(any(InvStockEntity.class))).thenReturn(1);
        org.mockito.Mockito.lenient().when(movementMapper.insert(any(InvMovementEntity.class))).thenAnswer(inv -> {
            movements.add(inv.getArgument(0));
            return 1;
        });
        org.mockito.Mockito.lenient().when(movementMapper.selectMaps(any())).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(stockMapper.selectList(any())).thenReturn(List.of());
    }

    private static BigDecimal bd(String s) {
        return new BigDecimal(s);
    }

    @Test
    @DisplayName("首次入库建立移动平均成本")
    void firstStockInSetsAvgCost() {
        service.stockIn(WH, MAT, bd("100"), bd("50"), "receipt", 1L, OP);
        assertEquals(0, bd("100").compareTo(stock.getQty()));
        assertEquals(0, bd("50").compareTo(stock.getAvgCost()));
    }

    @Test
    @DisplayName("移动平均：(100*50 + 100*60)/200 = 55")
    void movingAverageRecomputed() {
        service.stockIn(WH, MAT, bd("100"), bd("50"), "receipt", 1L, OP);
        service.stockIn(WH, MAT, bd("100"), bd("60"), "receipt", 2L, OP);

        assertEquals(0, bd("200").compareTo(stock.getQty()));
        assertEquals(0, bd("55.0000").compareTo(stock.getAvgCost()),
                "期望平均成本 55，实际 " + stock.getAvgCost());
    }

    @Test
    @DisplayName("不同单位换算：10*200 + 30*100 后再入 20*100")
    void movingAverageWithMixedLots() {
        service.stockIn(WH, MAT, bd("10"), bd("200"), "receipt", 1L, OP);   // 2000
        service.stockIn(WH, MAT, bd("30"), bd("100"), "receipt", 2L, OP);   // 3000
        service.stockIn(WH, MAT, bd("20"), bd("100"), "receipt", 3L, OP);   // 2000
        // (2000+3000+2000)/60 = 116.6667
        assertEquals(0, bd("60").compareTo(stock.getQty()));
        assertEquals(0, bd("116.6667").compareTo(stock.getAvgCost()),
                "期望 116.6667，实际 " + stock.getAvgCost());
    }

    @Test
    @DisplayName("出库按当前移动平均成本结转，且不改变平均成本")
    void stockOutUsesCurrentAvgCost() {
        service.stockIn(WH, MAT, bd("100"), bd("50"), "receipt", 1L, OP);
        service.stockIn(WH, MAT, bd("100"), bd("60"), "receipt", 2L, OP);

        BigDecimal unitCost = service.stockOut(WH, MAT, bd("50"), "delivery", 10L, OP);

        assertEquals(0, bd("55.0000").compareTo(unitCost), "出库单价应为 55");
        assertEquals(0, bd("150").compareTo(stock.getQty()));
        assertEquals(0, bd("55.0000").compareTo(stock.getAvgCost()), "出库不改变移动平均");
    }

    @Test
    @DisplayName("库存不足必须抛 409，且不写流水、不改数量")
    void insufficientStockRejected() {
        service.stockIn(WH, MAT, bd("10"), bd("50"), "receipt", 1L, OP);
        int movesBefore = movements.size();

        BizException e = assertThrows(BizException.class,
                () -> service.stockOut(WH, MAT, bd("20"), "delivery", 10L, OP));

        assertEquals(409, e.getCode());
        assertEquals(0, bd("10").compareTo(stock.getQty()), "失败后数量不应变化");
        assertEquals(movesBefore, movements.size(), "失败后不应写流水");
    }

    @Test
    @DisplayName("恰好出完允许（不允许负库存）")
    void exactOutAllowed() {
        service.stockIn(WH, MAT, bd("10"), bd("50"), "receipt", 1L, OP);
        service.stockOut(WH, MAT, bd("10"), "delivery", 10L, OP);
        assertEquals(0, BigDecimal.ZERO.compareTo(stock.getQty()));
    }

    @Test
    @DisplayName("并发首次入库：唯一键冲突后重查成功（R-08/B03）")
    void concurrentFirstInsertRetriesOnDuplicateKey() {
        org.mockito.Mockito.reset(stockMapper);
        InvStockEntity rival = new InvStockEntity();
        rival.setId(2L);
        rival.setWarehouseId(WH);
        rival.setMaterialId(MAT);
        rival.setQty(bd("40"));
        rival.setAvgCost(bd("10"));

        org.mockito.Mockito.when(stockMapper.selectOne(org.mockito.ArgumentMatchers.any(
                        com.baomidou.mybatisplus.core.conditions.AbstractWrapper.class)))
                .thenReturn(null)
                .thenReturn(rival);
        org.mockito.Mockito.when(stockMapper.insert(org.mockito.ArgumentMatchers.any(InvStockEntity.class)))
                .thenThrow(new org.springframework.dao.DuplicateKeyException("uk_stock_wh_mat"));

        service.stockIn(WH, MAT, bd("10"), bd("50"), "receipt", 1L, OP);

        assertEquals(0, bd("50").compareTo(rival.getQty()), "在对手创建的记录上继续累加 40+10");
        assertEquals(0, bd("18.0000").compareTo(rival.getAvgCost()),
                "(40*10 + 10*50) / 50 = 18");
        assertEquals(1, movements.size(), "重试成功后仍须写流水");
    }

    @Test
    @DisplayName("对账：余额与流水推导不一致时返回差异清单（B04）")
    void reconcileDetectsMismatch() {
        when(movementMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("warehouseId", 1, "materialId", 1, "derivedQty", new BigDecimal("70"))));
        when(stockMapper.selectList(any())).thenReturn(List.of(stock)); // setUp 中 qty=0

        var mismatches = service.reconcile();

        assertEquals(1, mismatches.size(), "余额 0 ≠ 流水推导 70，必须检出");
        assertEquals(0, bd("-70").compareTo((BigDecimal) mismatches.get(0).get("diff")));
    }

    @Test
    @DisplayName("对账：余额与流水一致时返回空清单")
    void reconcileBalancedReturnsEmpty() {
        service.stockIn(WH, MAT, bd("100"), bd("50"), "receipt", 1L, OP);
        when(movementMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("warehouseId", 1, "materialId", 1, "derivedQty", new BigDecimal("100"))));
        when(stockMapper.selectList(any())).thenReturn(List.of(stock)); // qty=100

        assertEquals(0, service.reconcile().size());
    }

    @Test
    @DisplayName("流水方向、数量、成本可追溯到来源单据")
    void movementTraceable() {
        service.stockIn(WH, MAT, bd("100"), bd("50"), "receipt", 77L, OP);
        service.stockOut(WH, MAT, bd("30"), "delivery", 88L, OP);

        ArgumentCaptor<InvMovementEntity> cap = ArgumentCaptor.forClass(InvMovementEntity.class);
        org.mockito.Mockito.verify(movementMapper, org.mockito.Mockito.times(2)).insert(cap.capture());

        InvMovementEntity in = cap.getAllValues().get(0);
        assertEquals(1, in.getDirection());
        assertEquals("receipt", in.getDocType());
        assertEquals(77L, in.getDocId());
        assertEquals(0, bd("100").compareTo(in.getQty()));
        assertEquals(0, bd("50").compareTo(in.getUnitCost()));

        InvMovementEntity out = cap.getAllValues().get(1);
        assertEquals(2, out.getDirection());
        assertEquals("delivery", out.getDocType());
        assertEquals(88L, out.getDocId());
        assertEquals(0, bd("30").compareTo(out.getQty()));
    }

    @Test
    @DisplayName("流水推导余额必须等于现存量（对账不变量）")
    void movementBalanceMatchesStock() {
        service.stockIn(WH, MAT, bd("100"), bd("50"), "receipt", 1L, OP);
        service.stockIn(WH, MAT, bd("100"), bd("60"), "receipt", 2L, OP);
        service.stockOut(WH, MAT, bd("30"), "delivery", 3L, OP);
        service.stockOut(WH, MAT, bd("20"), "delivery", 4L, OP);

        BigDecimal fromMovements = movements.stream()
                .map(m -> m.getDirection() == 1 ? m.getQty() : m.getQty().negate())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(0, fromMovements.compareTo(stock.getQty()),
                "流水推导 " + fromMovements + " ≠ 现存量 " + stock.getQty());
    }

    @Test
    @DisplayName("批次号登记在流水上，空白批归一为 null")
    void batchNoRecordedOnMovement() {
        service.stockIn(WH, MAT, bd("10"), bd("50"), "B01", "receipt", 1L, OP);
        service.stockIn(WH, MAT, bd("10"), bd("50"), "  ", "receipt", 2L, OP);

        assertEquals("B01", movements.get(0).getBatchNo());
        assertEquals(null, movements.get(1).getBatchNo());
    }

    @Test
    @DisplayName("安全库存预警：低于安全库存才列出，gap=安全-现存")
    void alertsListsOnlyBelowSafety() {
        InvStockEntity below = stockRow(1L, 1L, "5");
        InvStockEntity above = stockRow(2L, 1L, "50");
        MaterialEntity matBelow = material(1L, "M1", "甲材料", "10");
        MaterialEntity matAbove = material(2L, "M2", "乙材料", "10");

        when(stockMapper.selectList(any())).thenReturn(List.of(below, above));
        when(materialMapper.selectBatchIds(any())).thenReturn(List.of(matBelow, matAbove));

        var rows = service.alerts();

        assertEquals(1, rows.size());
        assertEquals(1L, rows.get(0).get("materialId"));
        assertEquals(0, bd("5").compareTo((BigDecimal) rows.get(0).get("gap")));
    }

    @Test
    @DisplayName("月加权报表：期初+本期入出汇总，加权单价=金额/数量")
    void monthlyWeightedComputes() {
        InvMovementEntity opening = movement(1L, "100", "5000", "2026-09-20T10:00:00");
        InvMovementEntity in = movement(1L, "100", "6000", "2026-10-05T10:00:00");
        InvMovementEntity out = movement(2L, "30", "1650", "2026-10-10T10:00:00");

        when(movementMapper.selectList(any())).thenReturn(List.of(opening, in, out));
        when(materialMapper.selectBatchIds(any())).thenReturn(List.of());

        var result = service.monthlyWeighted("2026-10", null);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("rows");
        assertEquals(1, rows.size());
        Map<String, Object> row = rows.get(0);
        assertEquals(0, bd("100").compareTo((BigDecimal) row.get("openingQty")));
        assertEquals(0, bd("5000").compareTo((BigDecimal) row.get("openingAmount")));
        assertEquals(0, bd("100").compareTo((BigDecimal) row.get("inQty")));
        assertEquals(0, bd("6000").compareTo((BigDecimal) row.get("inAmount")));
        assertEquals(0, bd("30").compareTo((BigDecimal) row.get("outQty")));
        assertEquals(0, bd("170").compareTo((BigDecimal) row.get("closingQty")));
        assertEquals(0, bd("55.0000").compareTo((BigDecimal) row.get("weightedAvg")));
        assertEquals(0, bd("100").compareTo((BigDecimal) result.get("totalInQty")));
    }

    @Test
    @DisplayName("月加权报表：期间格式非法 400")
    void monthlyWeightedBadPeriod() {
        BizException e = assertThrows(BizException.class,
                () -> service.monthlyWeighted("2026-10-16", null));
        assertEquals(400, e.getCode());
    }

    private InvStockEntity stockRow(Long materialId, Long warehouseId, String qty) {
        InvStockEntity s = new InvStockEntity();
        s.setId(materialId);
        s.setWarehouseId(warehouseId);
        s.setMaterialId(materialId);
        s.setQty(bd(qty));
        s.setAvgCost(bd("1"));
        return s;
    }

    private MaterialEntity material(Long id, String code, String name, String safetyStock) {
        MaterialEntity m = new MaterialEntity();
        m.setId(id);
        m.setCode(code);
        m.setName(name);
        m.setSafetyStock(bd(safetyStock));
        return m;
    }

    private InvMovementEntity movement(long direction, String qty, String totalCost, String movedAt) {
        InvMovementEntity m = new InvMovementEntity();
        m.setDirection((int) direction);
        m.setWarehouseId(1L);
        m.setMaterialId(1L);
        m.setQty(bd(qty));
        m.setUnitCost(BigDecimal.ZERO);
        m.setTotalCost(bd(totalCost));
        m.setMovedAt(java.time.LocalDateTime.parse(movedAt));
        return m;
    }
}