package com.aierp.module.inventory.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.base.entity.MaterialEntity;
import com.aierp.module.base.mapper.MaterialMapper;
import com.aierp.module.inventory.entity.InvMovementEntity;
import com.aierp.module.inventory.entity.InvStockEntity;
import com.aierp.module.inventory.mapper.InvMovementMapper;
import com.aierp.module.inventory.mapper.InvStockMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 库存核心：现存量 + 移动平均计价
 *
 * 一致性口径（流程文件 §4 步骤 1.3 / 任务 B01）：
 *   现存量 inv_stock.qty  ←→  流水推导 Σ(in.qty) − Σ(out.qty) 必须恒等；
 *   余额更新与流水写入在同一事务（本类方法均 @Transactional）；
 *   并发策略：SELECT ... FOR UPDATE 行锁（stockIn/stockOut 事务内），
 *   首次创建库存记录捕获唯一键冲突后重查（uk_stock_wh_mat）。
 */
@Service
public class InventoryService {

    private final InvStockMapper stockMapper;
    private final InvMovementMapper movementMapper;
    private final MaterialMapper materialMapper;

    public InventoryService(InvStockMapper stockMapper, InvMovementMapper movementMapper,
                            MaterialMapper materialMapper) {
        this.stockMapper = stockMapper;
        this.movementMapper = movementMapper;
        this.materialMapper = materialMapper;
    }

    /**
     * 入库：更新移动平均成本，写流水
     */
    @Transactional
    public InvStockEntity stockIn(Long warehouseId, Long materialId, BigDecimal qty,
                                  BigDecimal unitCost, String docType, Long docId, Long operator) {
        return stockIn(warehouseId, materialId, qty, unitCost, null, docType, docId, operator);
    }

    /**
     * 入库（带批次号）：批次仅登记在流水上，库存仍按仓库+物料汇总。
     */
    @Transactional
    public InvStockEntity stockIn(Long warehouseId, Long materialId, BigDecimal qty,
                                  BigDecimal unitCost, String batchNo,
                                  String docType, Long docId, Long operator) {
        InvStockEntity stock = getOrCreateStockForUpdate(warehouseId, materialId);
        BigDecimal oldQty = stock.getQty();
        BigDecimal oldCost = stock.getAvgCost();
        BigDecimal newQty = oldQty.add(qty);
        // 移动平均：(旧数量*旧成本 + 入库数量*入库成本) / 新数量
        BigDecimal newCost = newQty.compareTo(BigDecimal.ZERO) == 0 ? unitCost
                : oldQty.multiply(oldCost).add(qty.multiply(unitCost))
                        .divide(newQty, 4, RoundingMode.HALF_UP);
        stock.setQty(newQty);
        stock.setAvgCost(newCost);
        stockMapper.updateById(stock);
        writeMovement(docType, docId, 1, warehouseId, materialId, batchNo, qty, unitCost, operator);
        return stock;
    }

    /**
     * 出库：校验现存量充足，按当前移动平均成本结转
     * @return 出库成本单价
     */
    @Transactional
    public BigDecimal stockOut(Long warehouseId, Long materialId, BigDecimal qty,
                               String docType, Long docId, Long operator) {
        return stockOut(warehouseId, materialId, qty, null, docType, docId, operator);
    }

    /**
     * 出库（带批次号）：校验现存量充足，按当前移动平均成本结转。
     * @return 出库成本单价
     */
    @Transactional
    public BigDecimal stockOut(Long warehouseId, Long materialId, BigDecimal qty, String batchNo,
                               String docType, Long docId, Long operator) {
        InvStockEntity stock = getOrCreateStockForUpdate(warehouseId, materialId);
        if (stock.getQty().compareTo(qty) < 0) {
            throw new BizException(409, "现存量不足：warehouse=" + warehouseId
                    + " material=" + materialId + " 现存=" + stock.getQty() + " 需求=" + qty);
        }
        BigDecimal unitCost = stock.getAvgCost();
        stock.setQty(stock.getQty().subtract(qty));
        stockMapper.updateById(stock);
        writeMovement(docType, docId, 2, warehouseId, materialId, batchNo, qty, unitCost, operator);
        return unitCost;
    }

    public InvStockEntity getStock(Long warehouseId, Long materialId) {
        return stockMapper.selectOne(new LambdaQueryWrapper<InvStockEntity>()
                .eq(InvStockEntity::getWarehouseId, warehouseId)
                .eq(InvStockEntity::getMaterialId, materialId));
    }

    public com.baomidou.mybatisplus.extension.plugins.pagination.Page<InvStockEntity> pageStock(
            long page, long size, Long warehouseId, Long materialId) {
        return stockMapper.selectPage(
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(page, size),
                new LambdaQueryWrapper<InvStockEntity>()
                        .eq(warehouseId != null, InvStockEntity::getWarehouseId, warehouseId)
                        .eq(materialId != null, InvStockEntity::getMaterialId, materialId)
                        .orderByAsc(InvStockEntity::getMaterialId));
    }

    /**
     * 安全库存预警：现存低于物料安全库存（safety_stock > 0）的清单。
     * 每项含 warehouseId/materialId/code/name/qty/safetyStock/gap。
     */
    public List<Map<String, Object>> alerts() {
        List<InvStockEntity> stocks = stockMapper.selectList(new LambdaQueryWrapper<InvStockEntity>());
        if (stocks.isEmpty()) {
            return List.of();
        }
        Set<Long> materialIds = stocks.stream().map(InvStockEntity::getMaterialId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, MaterialEntity> materialMap = materialMapper.selectBatchIds(materialIds).stream()
                .collect(Collectors.toMap(MaterialEntity::getId, m -> m));

        List<Map<String, Object>> rows = new ArrayList<>();
        for (InvStockEntity s : stocks) {
            MaterialEntity mat = materialMap.get(s.getMaterialId());
            if (mat == null || mat.getSafetyStock() == null
                    || mat.getSafetyStock().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            if (s.getQty().compareTo(mat.getSafetyStock()) < 0) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("warehouseId", s.getWarehouseId());
                row.put("materialId", s.getMaterialId());
                row.put("code", mat.getCode());
                row.put("name", mat.getName());
                row.put("qty", s.getQty());
                row.put("safetyStock", mat.getSafetyStock());
                row.put("gap", mat.getSafetyStock().subtract(s.getQty()));
                rows.add(row);
            }
        }
        return rows;
    }

    /**
     * 月度加权平均报表：按 期间(YYYY-MM) + 仓库 汇总期初/本期入出/期末与加权单价。
     * 仅报表计算，不改变移动平均账（账仍为逐笔移动平均）。
     */
    public Map<String, Object> monthlyWeighted(String period, Long warehouseId) {
        String p = (period == null || period.isBlank()) ? YearMonth.now().toString() : period.trim();
        YearMonth ym;
        try {
            ym = YearMonth.parse(p);
        } catch (Exception e) {
            throw new BizException(400, "期间格式应为 YYYY-MM，实际：" + p);
        }
        LocalDateTime start = ym.atDay(1).atStartOfDay();
        LocalDateTime end = ym.plusMonths(1).atDay(1).atStartOfDay();

        List<InvMovementEntity> all = movementMapper.selectList(new LambdaQueryWrapper<InvMovementEntity>()
                .eq(warehouseId != null, InvMovementEntity::getWarehouseId, warehouseId)
                .lt(InvMovementEntity::getMovedAt, end)
                .orderByAsc(InvMovementEntity::getMovedAt));

        // key = warehouse|material → [期初数量, 期初金额, 入数量, 入金额, 出数量, 出金额]
        Map<String, BigDecimal[]> agg = new LinkedHashMap<>();
        Set<Long> materialIds = new LinkedHashSet<>();
        for (InvMovementEntity m : all) {
            String key = m.getWarehouseId() + "|" + m.getMaterialId();
            BigDecimal[] a = agg.computeIfAbsent(key,
                    k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                            BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
            boolean inbound = m.getDirection() != null && m.getDirection() == 1;
            BigDecimal qty = m.getQty() == null ? BigDecimal.ZERO : m.getQty();
            BigDecimal amt = m.getTotalCost() == null ? BigDecimal.ZERO : m.getTotalCost();
            if (m.getMovedAt().isBefore(start)) {
                a[0] = inbound ? a[0].add(qty) : a[0].subtract(qty);
                a[1] = inbound ? a[1].add(amt) : a[1].subtract(amt);
            } else if (inbound) {
                a[2] = a[2].add(qty);
                a[3] = a[3].add(amt);
            } else {
                a[4] = a[4].add(qty);
                a[5] = a[5].add(amt);
            }
            materialIds.add(m.getMaterialId());
        }

        Map<Long, MaterialEntity> materialMap = materialIds.isEmpty() ? Map.of()
                : materialMapper.selectBatchIds(materialIds).stream()
                        .collect(Collectors.toMap(MaterialEntity::getId, m -> m));

        List<Map<String, Object>> rows = new ArrayList<>();
        BigDecimal totalInQty = BigDecimal.ZERO;
        BigDecimal totalInAmount = BigDecimal.ZERO;
        BigDecimal totalOutQty = BigDecimal.ZERO;
        BigDecimal totalOutAmount = BigDecimal.ZERO;
        for (Map.Entry<String, BigDecimal[]> e : agg.entrySet()) {
            String[] parts = e.getKey().split("\\|");
            BigDecimal[] a = e.getValue();
            BigDecimal denomQty = a[0].add(a[2]);
            BigDecimal denomAmount = a[1].add(a[3]);
            BigDecimal weighted = denomQty.compareTo(BigDecimal.ZERO) > 0
                    ? denomAmount.divide(denomQty, 4, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            Long matId = Long.parseLong(parts[1]);
            MaterialEntity mat = materialMap.get(matId);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("warehouseId", Long.parseLong(parts[0]));
            row.put("materialId", matId);
            row.put("code", mat == null ? null : mat.getCode());
            row.put("name", mat == null ? null : mat.getName());
            row.put("openingQty", a[0]);
            row.put("openingAmount", a[1]);
            row.put("inQty", a[2]);
            row.put("inAmount", a[3]);
            row.put("outQty", a[4]);
            row.put("outAmount", a[5]);
            row.put("closingQty", a[0].add(a[2]).subtract(a[4]));
            row.put("weightedAvg", weighted);
            rows.add(row);
            totalInQty = totalInQty.add(a[2]);
            totalInAmount = totalInAmount.add(a[3]);
            totalOutQty = totalOutQty.add(a[4]);
            totalOutAmount = totalOutAmount.add(a[5]);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("period", p);
        result.put("rows", rows);
        result.put("totalInQty", totalInQty);
        result.put("totalInAmount", totalInAmount);
        result.put("totalOutQty", totalOutQty);
        result.put("totalOutAmount", totalOutAmount);
        return result;
    }

    /**
     * 流水对账：返回余额与流水推导不一致的物料清单（任务 B04）。
     * 每项含 warehouseId/materialId/stockQty/derivedQty/diff。
     */
    public List<Map<String, Object>> reconcile() {
        List<Map<String, Object>> derived = movementMapper.selectMaps(new QueryWrapper<InvMovementEntity>()
                .select("warehouse_id AS warehouseId", "material_id AS materialId",
                        "SUM(CASE WHEN direction = 1 THEN qty ELSE -qty END) AS derivedQty")
                .groupBy("warehouse_id, material_id"));

        Map<String, BigDecimal> derivedMap = new java.util.HashMap<>();
        for (Map<String, Object> row : derived) {
            String key = row.get("warehouseId") + "|" + row.get("materialId");
            Object v = row.get("derivedQty");
            derivedMap.put(key, v == null ? BigDecimal.ZERO : new BigDecimal(v.toString()));
        }

        List<InvStockEntity> stocks = stockMapper.selectList(new LambdaQueryWrapper<InvStockEntity>());
        Map<String, InvStockEntity> stockMap = new java.util.HashMap<>();
        for (InvStockEntity s : stocks) {
            stockMap.put(s.getWarehouseId() + "|" + s.getMaterialId(), s);
        }

        List<Map<String, Object>> mismatches = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> e : derivedMap.entrySet()) {
            InvStockEntity s = stockMap.get(e.getKey());
            BigDecimal stockQty = s == null ? BigDecimal.ZERO : s.getQty();
            if (stockQty.compareTo(e.getValue()) != 0) {
                mismatches.add(mismatch(e.getKey(), stockQty, e.getValue()));
            }
        }
        for (Map.Entry<String, InvStockEntity> e : stockMap.entrySet()) {
            if (!derivedMap.containsKey(e.getKey())
                    && e.getValue().getQty().compareTo(BigDecimal.ZERO) != 0) {
                mismatches.add(mismatch(e.getKey(), e.getValue().getQty(), BigDecimal.ZERO));
            }
        }
        return mismatches;
    }

    private Map<String, Object> mismatch(String key, BigDecimal stockQty, BigDecimal derivedQty) {
        String[] parts = key.split("\\|");
        return Map.of(
                "warehouseId", Long.parseLong(parts[0]),
                "materialId", Long.parseLong(parts[1]),
                "stockQty", stockQty,
                "derivedQty", derivedQty,
                "diff", stockQty.subtract(derivedQty));
    }

    /**
     * 事务内加锁读取（不存在则创建）。捕获 uk_stock_wh_mat 冲突后重查，
     * 解决并发首次入库竞态（R-08）。
     */
    private InvStockEntity getOrCreateStockForUpdate(Long warehouseId, Long materialId) {
        InvStockEntity stock = selectForUpdate(warehouseId, materialId);
        if (stock != null) {
            return stock;
        }
        InvStockEntity created = new InvStockEntity();
        created.setWarehouseId(warehouseId);
        created.setMaterialId(materialId);
        created.setQty(BigDecimal.ZERO);
        created.setAvgCost(BigDecimal.ZERO);
        try {
            stockMapper.insert(created);
            return created;
        } catch (DuplicateKeyException e) {
            stock = selectForUpdate(warehouseId, materialId);
            if (stock == null) {
                throw new BizException(500, "库存记录创建冲突后重查失败：warehouse="
                        + warehouseId + " material=" + materialId);
            }
            return stock;
        }
    }

    private InvStockEntity selectForUpdate(Long warehouseId, Long materialId) {
        return stockMapper.selectOne(new LambdaQueryWrapper<InvStockEntity>()
                .eq(InvStockEntity::getWarehouseId, warehouseId)
                .eq(InvStockEntity::getMaterialId, materialId)
                .last("FOR UPDATE"));
    }

    private void writeMovement(String docType, Long docId, int direction,
                               Long warehouseId, Long materialId, String batchNo, BigDecimal qty,
                               BigDecimal unitCost, Long operator) {
        InvMovementEntity move = new InvMovementEntity();
        move.setDocType(docType);
        move.setDocId(docId);
        move.setDirection(direction);
        move.setWarehouseId(warehouseId);
        move.setMaterialId(materialId);
        move.setBatchNo(batchNo == null || batchNo.isBlank() ? null : batchNo.trim());
        move.setQty(qty);
        move.setUnitCost(unitCost);
        move.setTotalCost(unitCost.multiply(qty).setScale(2, RoundingMode.HALF_UP));
        move.setMovedAt(LocalDateTime.now());
        move.setCreateBy(operator);
        movementMapper.insert(move);
    }
}
