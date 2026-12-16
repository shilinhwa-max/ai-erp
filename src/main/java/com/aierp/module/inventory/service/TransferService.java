package com.aierp.module.inventory.service;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.inventory.dto.TransferSaveReq;
import com.aierp.module.inventory.entity.InvTransferEntity;
import com.aierp.module.inventory.entity.InvTransferItemEntity;
import com.aierp.module.inventory.mapper.InvTransferItemMapper;
import com.aierp.module.inventory.mapper.InvTransferMapper;
import com.aierp.module.system.service.CustomFieldService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 库存调拨：草稿 → 过账（源仓出库 → 目标仓入库，成本按源仓移动平均结转）。
 */
@Service
public class TransferService {

    private static final String TABLE_KEY = "inv_transfer";

    private final InvTransferMapper transferMapper;
    private final InvTransferItemMapper itemMapper;
    private final InventoryService inventoryService;
    private final DocNoGenerator docNoGenerator;
    private final EventPublisher eventPublisher;
    private final CustomFieldService customFieldService;

    public TransferService(InvTransferMapper transferMapper, InvTransferItemMapper itemMapper,
                           InventoryService inventoryService, DocNoGenerator docNoGenerator,
                           EventPublisher eventPublisher, CustomFieldService customFieldService) {
        this.transferMapper = transferMapper;
        this.itemMapper = itemMapper;
        this.inventoryService = inventoryService;
        this.docNoGenerator = docNoGenerator;
        this.eventPublisher = eventPublisher;
        this.customFieldService = customFieldService;
    }

    public Page<InvTransferEntity> page(long page, long size, String status) {
        Page<InvTransferEntity> result = transferMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<InvTransferEntity>()
                        .eq(status != null && !status.isBlank(), InvTransferEntity::getStatus, status)
                        .orderByDesc(InvTransferEntity::getId));
        result.getRecords().forEach(this::fillExt);
        return result;
    }

    public InvTransferEntity require(Long id) {
        InvTransferEntity doc = transferMapper.selectById(id);
        if (doc == null) {
            throw new BizException(404, "调拨单不存在");
        }
        fillExt(doc);
        return doc;
    }

    private void fillExt(InvTransferEntity doc) {
        doc.setExt(customFieldService.parseExt(doc.getExtJson()));
    }

    public List<InvTransferItemEntity> items(Long transferId) {
        return itemMapper.selectList(new LambdaQueryWrapper<InvTransferItemEntity>()
                .eq(InvTransferItemEntity::getTransferId, transferId)
                .orderByAsc(InvTransferItemEntity::getLineNo));
    }

    @Transactional
    public Long create(TransferSaveReq req) {
        if (req.getFromWarehouseId().equals(req.getToWarehouseId())) {
            throw new BizException(400, "调出仓与调入仓不能相同");
        }
        InvTransferEntity doc = new InvTransferEntity();
        doc.setDocNo(docNoGenerator.next("TR"));
        doc.setFromWarehouseId(req.getFromWarehouseId());
        doc.setToWarehouseId(req.getToWarehouseId());
        doc.setTransferDate(req.getTransferDate() == null ? LocalDate.now() : req.getTransferDate());
        doc.setStatus("draft");
        doc.setRemark(req.getRemark());
        doc.setExtJson(customFieldService.serializeExt(
                customFieldService.validateAndNormalizeExt(TABLE_KEY, req.getExt())));
        transferMapper.insert(doc);

        int lineNo = 1;
        for (TransferSaveReq.Item item : req.getItems()) {
            InvTransferItemEntity row = new InvTransferItemEntity();
            row.setTransferId(doc.getId());
            row.setLineNo(lineNo++);
            row.setMaterialId(item.getMaterialId());
            row.setQty(item.getQty());
            row.setBatchNo(blankToNull(item.getBatchNo()));
            row.setUnitCost(BigDecimal.ZERO);
            row.setAmount(BigDecimal.ZERO);
            itemMapper.insert(row);
        }
        eventPublisher.publish("inventory", "transfer", doc.getId(), "created",
                "库存调拨单 " + doc.getDocNo() + " 已创建",
                Map.of("docNo", doc.getDocNo(), "itemCount", req.getItems().size()));
        return doc.getId();
    }

    @Transactional
    public void post(Long id, Long operator) {
        InvTransferEntity doc = require(id);
        if (!"draft".equals(doc.getStatus())) {
            throw new BizException(400, "仅草稿调拨单可过账");
        }
        List<InvTransferItemEntity> rows = items(id);
        if (rows.isEmpty()) {
            throw new BizException(400, "调拨单无明细，不能过账");
        }
        for (InvTransferItemEntity row : rows) {
            BigDecimal unitCost = inventoryService.stockOut(doc.getFromWarehouseId(),
                    row.getMaterialId(), row.getQty(), row.getBatchNo(),
                    "transfer_out", doc.getId(), operator);
            inventoryService.stockIn(doc.getToWarehouseId(),
                    row.getMaterialId(), row.getQty(), unitCost, row.getBatchNo(),
                    "transfer_in", doc.getId(), operator);
            row.setUnitCost(unitCost);
            row.setAmount(unitCost.multiply(row.getQty()).setScale(2, RoundingMode.HALF_UP));
            itemMapper.updateById(row);
        }
        doc.setStatus("posted");
        transferMapper.updateById(doc);
        eventPublisher.publish("inventory", "transfer", id, "posted",
                "库存调拨单 " + doc.getDocNo() + " 已过账",
                Map.of("docNo", doc.getDocNo(), "itemCount", rows.size()));
    }

    @Transactional
    public void delete(Long id) {
        InvTransferEntity doc = require(id);
        if (!"draft".equals(doc.getStatus())) {
            throw new BizException(400, "仅草稿调拨单可删除");
        }
        transferMapper.deleteById(id);
        itemMapper.delete(new LambdaQueryWrapper<InvTransferItemEntity>()
                .eq(InvTransferItemEntity::getTransferId, id));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
