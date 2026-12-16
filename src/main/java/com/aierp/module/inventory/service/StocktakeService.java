package com.aierp.module.inventory.service;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.inventory.dto.StocktakeSaveReq;
import com.aierp.module.inventory.entity.InvStockEntity;
import com.aierp.module.inventory.entity.InvStocktakeEntity;
import com.aierp.module.inventory.entity.InvStocktakeItemEntity;
import com.aierp.module.inventory.mapper.InvStocktakeItemMapper;
import com.aierp.module.inventory.mapper.InvStocktakeMapper;
import com.aierp.module.system.service.CustomFieldService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 库存盘点：建单快照账面数 → 过账按差异调整（盘盈按当前移动平均入库，盘亏出库）。
 */
@Service
public class StocktakeService {

    private static final String TABLE_KEY = "inv_stocktake";

    private final InvStocktakeMapper stocktakeMapper;
    private final InvStocktakeItemMapper itemMapper;
    private final InventoryService inventoryService;
    private final DocNoGenerator docNoGenerator;
    private final EventPublisher eventPublisher;
    private final CustomFieldService customFieldService;

    public StocktakeService(InvStocktakeMapper stocktakeMapper, InvStocktakeItemMapper itemMapper,
                            InventoryService inventoryService, DocNoGenerator docNoGenerator,
                            EventPublisher eventPublisher, CustomFieldService customFieldService) {
        this.stocktakeMapper = stocktakeMapper;
        this.itemMapper = itemMapper;
        this.inventoryService = inventoryService;
        this.docNoGenerator = docNoGenerator;
        this.eventPublisher = eventPublisher;
        this.customFieldService = customFieldService;
    }

    public Page<InvStocktakeEntity> page(long page, long size, String status) {
        Page<InvStocktakeEntity> result = stocktakeMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<InvStocktakeEntity>()
                        .eq(status != null && !status.isBlank(), InvStocktakeEntity::getStatus, status)
                        .orderByDesc(InvStocktakeEntity::getId));
        result.getRecords().forEach(this::fillExt);
        return result;
    }

    public InvStocktakeEntity require(Long id) {
        InvStocktakeEntity doc = stocktakeMapper.selectById(id);
        if (doc == null) {
            throw new BizException(404, "盘点单不存在");
        }
        fillExt(doc);
        return doc;
    }

    private void fillExt(InvStocktakeEntity doc) {
        doc.setExt(customFieldService.parseExt(doc.getExtJson()));
    }

    public List<InvStocktakeItemEntity> items(Long stocktakeId) {
        return itemMapper.selectList(new LambdaQueryWrapper<InvStocktakeItemEntity>()
                .eq(InvStocktakeItemEntity::getStocktakeId, stocktakeId)
                .orderByAsc(InvStocktakeItemEntity::getLineNo));
    }

    @Transactional
    public Long create(StocktakeSaveReq req) {
        InvStocktakeEntity doc = new InvStocktakeEntity();
        doc.setDocNo(docNoGenerator.next("ST"));
        doc.setWarehouseId(req.getWarehouseId());
        doc.setStocktakeDate(req.getStocktakeDate() == null ? LocalDate.now() : req.getStocktakeDate());
        doc.setStatus("draft");
        doc.setRemark(req.getRemark());
        doc.setExtJson(customFieldService.serializeExt(
                customFieldService.validateAndNormalizeExt(TABLE_KEY, req.getExt())));
        stocktakeMapper.insert(doc);

        int lineNo = 1;
        for (StocktakeSaveReq.Item item : req.getItems()) {
            InvStockEntity stock = inventoryService.getStock(doc.getWarehouseId(), item.getMaterialId());
            InvStocktakeItemEntity row = new InvStocktakeItemEntity();
            row.setStocktakeId(doc.getId());
            row.setLineNo(lineNo++);
            row.setMaterialId(item.getMaterialId());
            row.setBookQty(stock == null || stock.getQty() == null ? BigDecimal.ZERO : stock.getQty());
            row.setActualQty(item.getActualQty());
            row.setDiffQty(BigDecimal.ZERO);
            row.setBatchNo(blankToNull(item.getBatchNo()));
            itemMapper.insert(row);
        }
        eventPublisher.publish("inventory", "stocktake", doc.getId(), "created",
                "库存盘点单 " + doc.getDocNo() + " 已创建",
                Map.of("docNo", doc.getDocNo(), "itemCount", req.getItems().size()));
        return doc.getId();
    }

    @Transactional
    public void post(Long id, Long operator) {
        InvStocktakeEntity doc = require(id);
        if (!"draft".equals(doc.getStatus())) {
            throw new BizException(400, "仅草稿盘点单可过账");
        }
        List<InvStocktakeItemEntity> rows = items(id);
        if (rows.isEmpty()) {
            throw new BizException(400, "盘点单无明细，不能过账");
        }
        int adjusted = 0;
        for (InvStocktakeItemEntity row : rows) {
            BigDecimal diff = row.getActualQty().subtract(row.getBookQty());
            if (diff.signum() > 0) {
                InvStockEntity stock = inventoryService.getStock(doc.getWarehouseId(), row.getMaterialId());
                BigDecimal unitCost = stock == null || stock.getAvgCost() == null
                        ? BigDecimal.ZERO : stock.getAvgCost();
                inventoryService.stockIn(doc.getWarehouseId(), row.getMaterialId(), diff,
                        unitCost, row.getBatchNo(), "stocktake", doc.getId(), operator);
                adjusted++;
            } else if (diff.signum() < 0) {
                inventoryService.stockOut(doc.getWarehouseId(), row.getMaterialId(), diff.negate(),
                        row.getBatchNo(), "stocktake", doc.getId(), operator);
                adjusted++;
            }
            row.setDiffQty(diff);
            itemMapper.updateById(row);
        }
        doc.setStatus("posted");
        stocktakeMapper.updateById(doc);
        eventPublisher.publish("inventory", "stocktake", id, "posted",
                "库存盘点单 " + doc.getDocNo() + " 已过账",
                Map.of("docNo", doc.getDocNo(), "adjustedLines", adjusted));
    }

    @Transactional
    public void delete(Long id) {
        InvStocktakeEntity doc = require(id);
        if (!"draft".equals(doc.getStatus())) {
            throw new BizException(400, "仅草稿盘点单可删除");
        }
        stocktakeMapper.deleteById(id);
        itemMapper.delete(new LambdaQueryWrapper<InvStocktakeItemEntity>()
                .eq(InvStocktakeItemEntity::getStocktakeId, id));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
