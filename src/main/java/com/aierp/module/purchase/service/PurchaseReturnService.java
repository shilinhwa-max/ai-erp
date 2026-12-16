package com.aierp.module.purchase.service;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.inventory.service.InventoryService;
import com.aierp.module.purchase.dto.PurReturnSaveReq;
import com.aierp.module.purchase.entity.PurReturnEntity;
import com.aierp.module.purchase.entity.PurReturnItemEntity;
import com.aierp.module.purchase.mapper.PurReturnItemMapper;
import com.aierp.module.purchase.mapper.PurReturnMapper;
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
 * 采购退货：草稿 → 过账（退货出库；成本按当前移动平均口径，不追溯原单成本）。
 */
@Service
public class PurchaseReturnService {

    private static final String TABLE_KEY = "purchase_return";

    private final PurReturnMapper returnMapper;
    private final PurReturnItemMapper itemMapper;
    private final InventoryService inventoryService;
    private final DocNoGenerator docNoGenerator;
    private final EventPublisher eventPublisher;
    private final CustomFieldService customFieldService;

    public PurchaseReturnService(PurReturnMapper returnMapper, PurReturnItemMapper itemMapper,
                                 InventoryService inventoryService, DocNoGenerator docNoGenerator,
                                 EventPublisher eventPublisher, CustomFieldService customFieldService) {
        this.returnMapper = returnMapper;
        this.itemMapper = itemMapper;
        this.inventoryService = inventoryService;
        this.docNoGenerator = docNoGenerator;
        this.eventPublisher = eventPublisher;
        this.customFieldService = customFieldService;
    }

    public Page<PurReturnEntity> page(long page, long size, String status) {
        Page<PurReturnEntity> result = returnMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<PurReturnEntity>()
                        .eq(status != null && !status.isBlank(), PurReturnEntity::getStatus, status)
                        .orderByDesc(PurReturnEntity::getId));
        result.getRecords().forEach(this::fillExt);
        return result;
    }

    public PurReturnEntity require(Long id) {
        PurReturnEntity doc = returnMapper.selectById(id);
        if (doc == null) {
            throw new BizException(404, "采购退货单不存在");
        }
        fillExt(doc);
        return doc;
    }

    private void fillExt(PurReturnEntity doc) {
        doc.setExt(customFieldService.parseExt(doc.getExtJson()));
    }

    public List<PurReturnItemEntity> items(Long returnId) {
        return itemMapper.selectList(new LambdaQueryWrapper<PurReturnItemEntity>()
                .eq(PurReturnItemEntity::getReturnId, returnId)
                .orderByAsc(PurReturnItemEntity::getLineNo));
    }

    @Transactional
    public Long create(PurReturnSaveReq req) {
        PurReturnEntity doc = new PurReturnEntity();
        doc.setDocNo(docNoGenerator.next("PR"));
        doc.setSupplierId(req.getSupplierId());
        doc.setWarehouseId(req.getWarehouseId());
        doc.setReturnDate(req.getReturnDate() == null ? LocalDate.now() : req.getReturnDate());
        doc.setStatus("draft");
        doc.setRemark(req.getRemark());
        doc.setExtJson(customFieldService.serializeExt(
                customFieldService.validateAndNormalizeExt(TABLE_KEY, req.getExt())));
        returnMapper.insert(doc);

        int lineNo = 1;
        for (PurReturnSaveReq.Item item : req.getItems()) {
            PurReturnItemEntity row = new PurReturnItemEntity();
            row.setReturnId(doc.getId());
            row.setLineNo(lineNo++);
            row.setMaterialId(item.getMaterialId());
            row.setQty(item.getQty());
            row.setPrice(item.getPrice() == null ? BigDecimal.ZERO : item.getPrice());
            row.setBatchNo(blankToNull(item.getBatchNo()));
            itemMapper.insert(row);
        }
        eventPublisher.publish("purchase", "purchase_return", doc.getId(), "created",
                "采购退货单 " + doc.getDocNo() + " 已创建",
                Map.of("docNo", doc.getDocNo(), "itemCount", req.getItems().size()));
        return doc.getId();
    }

    @Transactional
    public void post(Long id, Long operator) {
        PurReturnEntity doc = require(id);
        if (!"draft".equals(doc.getStatus())) {
            throw new BizException(400, "仅草稿采购退货单可过账");
        }
        List<PurReturnItemEntity> rows = items(id);
        if (rows.isEmpty()) {
            throw new BizException(400, "采购退货单无明细，不能过账");
        }
        for (PurReturnItemEntity row : rows) {
            inventoryService.stockOut(doc.getWarehouseId(), row.getMaterialId(), row.getQty(),
                    row.getBatchNo(), "pur_return", doc.getId(), operator);
        }
        doc.setStatus("posted");
        returnMapper.updateById(doc);
        eventPublisher.publish("purchase", "purchase_return", id, "posted",
                "采购退货单 " + doc.getDocNo() + " 已过账",
                Map.of("docNo", doc.getDocNo(), "itemCount", rows.size()));
        eventPublisher.publish("inventory", "stock", id, "stock_changed",
                "采购退货导致现存量变化",
                Map.of("docNo", doc.getDocNo(), "direction", "out"));
    }

    @Transactional
    public void delete(Long id) {
        PurReturnEntity doc = require(id);
        if (!"draft".equals(doc.getStatus())) {
            throw new BizException(400, "仅草稿采购退货单可删除");
        }
        returnMapper.deleteById(id);
        itemMapper.delete(new LambdaQueryWrapper<PurReturnItemEntity>()
                .eq(PurReturnItemEntity::getReturnId, id));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
