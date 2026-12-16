package com.aierp.module.sale.service;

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
 * 销售退货：草稿 → 过账（退货入库；成本按当前移动平均口径，不追溯原单成本）。
 */
@Service
public class SaleReturnService {

    private static final String TABLE_KEY = "sale_return";

    private final SalReturnMapper returnMapper;
    private final SalReturnItemMapper itemMapper;
    private final InventoryService inventoryService;
    private final DocNoGenerator docNoGenerator;
    private final EventPublisher eventPublisher;
    private final CustomFieldService customFieldService;

    public SaleReturnService(SalReturnMapper returnMapper, SalReturnItemMapper itemMapper,
                             InventoryService inventoryService, DocNoGenerator docNoGenerator,
                             EventPublisher eventPublisher, CustomFieldService customFieldService) {
        this.returnMapper = returnMapper;
        this.itemMapper = itemMapper;
        this.inventoryService = inventoryService;
        this.docNoGenerator = docNoGenerator;
        this.eventPublisher = eventPublisher;
        this.customFieldService = customFieldService;
    }

    public Page<SalReturnEntity> page(long page, long size, String status) {
        Page<SalReturnEntity> result = returnMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<SalReturnEntity>()
                        .eq(status != null && !status.isBlank(), SalReturnEntity::getStatus, status)
                        .orderByDesc(SalReturnEntity::getId));
        result.getRecords().forEach(this::fillExt);
        return result;
    }

    public SalReturnEntity require(Long id) {
        SalReturnEntity doc = returnMapper.selectById(id);
        if (doc == null) {
            throw new BizException(404, "销售退货单不存在");
        }
        fillExt(doc);
        return doc;
    }

    private void fillExt(SalReturnEntity doc) {
        doc.setExt(customFieldService.parseExt(doc.getExtJson()));
    }

    public List<SalReturnItemEntity> items(Long returnId) {
        return itemMapper.selectList(new LambdaQueryWrapper<SalReturnItemEntity>()
                .eq(SalReturnItemEntity::getReturnId, returnId)
                .orderByAsc(SalReturnItemEntity::getLineNo));
    }

    @Transactional
    public Long create(SalReturnSaveReq req) {
        SalReturnEntity doc = new SalReturnEntity();
        doc.setDocNo(docNoGenerator.next("SR"));
        doc.setCustomerId(req.getCustomerId());
        doc.setWarehouseId(req.getWarehouseId());
        doc.setReturnDate(req.getReturnDate() == null ? LocalDate.now() : req.getReturnDate());
        doc.setStatus("draft");
        doc.setRemark(req.getRemark());
        doc.setExtJson(customFieldService.serializeExt(
                customFieldService.validateAndNormalizeExt(TABLE_KEY, req.getExt())));
        returnMapper.insert(doc);

        int lineNo = 1;
        for (SalReturnSaveReq.Item item : req.getItems()) {
            SalReturnItemEntity row = new SalReturnItemEntity();
            row.setReturnId(doc.getId());
            row.setLineNo(lineNo++);
            row.setMaterialId(item.getMaterialId());
            row.setQty(item.getQty());
            row.setPrice(item.getPrice() == null ? BigDecimal.ZERO : item.getPrice());
            row.setBatchNo(blankToNull(item.getBatchNo()));
            itemMapper.insert(row);
        }
        eventPublisher.publish("sales", "sale_return", doc.getId(), "created",
                "销售退货单 " + doc.getDocNo() + " 已创建",
                Map.of("docNo", doc.getDocNo(), "itemCount", req.getItems().size()));
        return doc.getId();
    }

    @Transactional
    public void post(Long id, Long operator) {
        SalReturnEntity doc = require(id);
        if (!"draft".equals(doc.getStatus())) {
            throw new BizException(400, "仅草稿销售退货单可过账");
        }
        List<SalReturnItemEntity> rows = items(id);
        if (rows.isEmpty()) {
            throw new BizException(400, "销售退货单无明细，不能过账");
        }
        for (SalReturnItemEntity row : rows) {
            InvStockEntity stock = inventoryService.getStock(doc.getWarehouseId(), row.getMaterialId());
            BigDecimal unitCost = stock == null || stock.getAvgCost() == null
                    ? BigDecimal.ZERO : stock.getAvgCost();
            inventoryService.stockIn(doc.getWarehouseId(), row.getMaterialId(), row.getQty(),
                    unitCost, row.getBatchNo(), "sale_return", doc.getId(), operator);
        }
        doc.setStatus("posted");
        returnMapper.updateById(doc);
        eventPublisher.publish("sales", "sale_return", id, "posted",
                "销售退货单 " + doc.getDocNo() + " 已过账",
                Map.of("docNo", doc.getDocNo(), "itemCount", rows.size()));
        eventPublisher.publish("inventory", "stock", id, "stock_changed",
                "销售退货导致现存量变化",
                Map.of("docNo", doc.getDocNo(), "direction", "in"));
    }

    @Transactional
    public void delete(Long id) {
        SalReturnEntity doc = require(id);
        if (!"draft".equals(doc.getStatus())) {
            throw new BizException(400, "仅草稿销售退货单可删除");
        }
        returnMapper.deleteById(id);
        itemMapper.delete(new LambdaQueryWrapper<SalReturnItemEntity>()
                .eq(SalReturnItemEntity::getReturnId, id));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
