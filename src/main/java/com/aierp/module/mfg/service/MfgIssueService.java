package com.aierp.module.mfg.service;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.inventory.entity.InvStockEntity;
import com.aierp.module.inventory.service.InventoryService;
import com.aierp.module.mfg.dto.MfgIssueSaveReq;
import com.aierp.module.mfg.entity.MfgIssueEntity;
import com.aierp.module.mfg.entity.MfgIssueItemEntity;
import com.aierp.module.mfg.entity.MfgOrderEntity;
import com.aierp.module.mfg.entity.MfgOrderMaterialEntity;
import com.aierp.module.mfg.mapper.MfgIssueItemMapper;
import com.aierp.module.mfg.mapper.MfgIssueMapper;
import com.aierp.module.mfg.mapper.MfgOrderMaterialMapper;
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
 * 生产领料 / 退料：草稿 → 过账。
 * - 领料过账：按领料仓移动平均成本出库，累计 issued_qty；
 * - 退料过账：按该物料最近领料成本入库（无则取当前移动平均），累计 returned_qty；
 * - 领料数量不得超过「需求 - 已领 + 已退」；退料不得超过「已领 - 已退」。
 */
@Service
public class MfgIssueService {

    private static final String TABLE_KEY = "mfg_issue";

    private final MfgIssueMapper issueMapper;
    private final MfgIssueItemMapper itemMapper;
    private final MfgOrderMaterialMapper orderMaterialMapper;
    private final MfgOrderService orderService;
    private final InventoryService inventoryService;
    private final DocNoGenerator docNoGenerator;
    private final EventPublisher eventPublisher;
    private final CustomFieldService customFieldService;

    public MfgIssueService(MfgIssueMapper issueMapper, MfgIssueItemMapper itemMapper,
                           MfgOrderMaterialMapper orderMaterialMapper, MfgOrderService orderService,
                           InventoryService inventoryService, DocNoGenerator docNoGenerator,
                           EventPublisher eventPublisher, CustomFieldService customFieldService) {
        this.issueMapper = issueMapper;
        this.itemMapper = itemMapper;
        this.orderMaterialMapper = orderMaterialMapper;
        this.orderService = orderService;
        this.inventoryService = inventoryService;
        this.docNoGenerator = docNoGenerator;
        this.eventPublisher = eventPublisher;
        this.customFieldService = customFieldService;
    }

    public Page<MfgIssueEntity> page(long page, long size, String issueType, String status, Long orderId) {
        Page<MfgIssueEntity> result = issueMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<MfgIssueEntity>()
                        .eq(issueType != null && !issueType.isBlank(), MfgIssueEntity::getIssueType, issueType)
                        .eq(status != null && !status.isBlank(), MfgIssueEntity::getStatus, status)
                        .eq(orderId != null, MfgIssueEntity::getOrderId, orderId)
                        .orderByDesc(MfgIssueEntity::getId));
        result.getRecords().forEach(this::fillExt);
        return result;
    }

    public MfgIssueEntity require(Long id) {
        MfgIssueEntity doc = issueMapper.selectById(id);
        if (doc == null) {
            throw new BizException(404, "领料单不存在");
        }
        fillExt(doc);
        return doc;
    }

    private void fillExt(MfgIssueEntity doc) {
        doc.setExt(customFieldService.parseExt(doc.getExtJson()));
    }

    public List<MfgIssueItemEntity> items(Long issueId) {
        return itemMapper.selectList(new LambdaQueryWrapper<MfgIssueItemEntity>()
                .eq(MfgIssueItemEntity::getIssueId, issueId)
                .orderByAsc(MfgIssueItemEntity::getLineNo));
    }

    @Transactional
    public Long create(MfgIssueSaveReq req) {
        String type = req.getIssueType() == null || req.getIssueType().isBlank() ? "issue" : req.getIssueType().trim();
        if (!"issue".equals(type) && !"return".equals(type)) {
            throw new BizException(400, "领退类型只能是 issue 或 return");
        }
        MfgOrderEntity order = orderService.require(req.getOrderId());
        if ("draft".equals(order.getStatus()) || "cancelled".equals(order.getStatus())) {
            throw new BizException(400, "生产订单未下达或已取消，不能领退料");
        }
        if ("closed".equals(order.getStatus())) {
            throw new BizException(400, "生产订单已关闭，不能领退料");
        }

        MfgIssueEntity doc = new MfgIssueEntity();
        doc.setDocNo(docNoGenerator.next("MI"));
        doc.setOrderId(req.getOrderId());
        doc.setIssueType(type);
        doc.setWarehouseId(req.getWarehouseId());
        doc.setIssueDate(req.getIssueDate() == null ? LocalDate.now() : req.getIssueDate());
        doc.setStatus("draft");
        doc.setRemark(req.getRemark());
        doc.setExtJson(customFieldService.serializeExt(
                customFieldService.validateAndNormalizeExt(TABLE_KEY, req.getExt())));

        // 先校验全部明细（超领/超退），再落单，避免产生无效单据号
        for (MfgIssueSaveReq.Item item : req.getItems()) {
            MfgOrderMaterialEntity om = orderService.requireMaterial(req.getOrderId(), item.getMaterialId());
            BigDecimal remain;
            if ("issue".equals(type)) {
                remain = om.getRequiredQty().subtract(om.getIssuedQty()).add(om.getReturnedQty());
            } else {
                remain = om.getIssuedQty().subtract(om.getReturnedQty());
            }
            if (item.getQty().compareTo(remain) > 0) {
                throw new BizException(400, ("issue".equals(type) ? "超领：" : "退料超量：")
                        + "物料 " + item.getMaterialId() + " 可" + ("issue".equals(type) ? "领" : "退")
                        + " " + remain.stripTrailingZeros().toPlainString() + "，本次 " + item.getQty());
            }
        }

        issueMapper.insert(doc);

        int lineNo = 1;
        for (MfgIssueSaveReq.Item item : req.getItems()) {
            MfgIssueItemEntity row = new MfgIssueItemEntity();
            row.setIssueId(doc.getId());
            row.setLineNo(lineNo++);
            row.setMaterialId(item.getMaterialId());
            row.setQty(item.getQty());
            row.setBatchNo(item.getBatchNo() == null || item.getBatchNo().isBlank() ? null : item.getBatchNo().trim());
            row.setUnitCost(BigDecimal.ZERO);
            row.setAmount(BigDecimal.ZERO);
            itemMapper.insert(row);
        }
        eventPublisher.publish("mfg", "issue", doc.getId(), "created",
                ("issue".equals(type) ? "生产领料单 " : "生产退料单 ") + doc.getDocNo() + " 已创建",
                Map.of("docNo", doc.getDocNo(), "orderId", req.getOrderId(), "itemCount", req.getItems().size()));
        return doc.getId();
    }

    @Transactional
    public void post(Long id, Long operator) {
        MfgIssueEntity doc = require(id);
        if (!"draft".equals(doc.getStatus())) {
            throw new BizException(400, "仅草稿领退料单可过账");
        }
        List<MfgIssueItemEntity> rows = items(id);
        if (rows.isEmpty()) {
            throw new BizException(400, "领退料单无明细，不能过账");
        }
        boolean isIssue = !"return".equals(doc.getIssueType());
        for (MfgIssueItemEntity row : rows) {
            MfgOrderMaterialEntity om = orderService.requireMaterial(doc.getOrderId(), row.getMaterialId());
            BigDecimal unitCost;
            if (isIssue) {
                unitCost = inventoryService.stockOut(doc.getWarehouseId(), row.getMaterialId(),
                        row.getQty(), row.getBatchNo(), "mfg_issue", doc.getId(), operator);
                om.setIssuedQty(om.getIssuedQty().add(row.getQty()));
                om.setUnitCost(unitCost);
            } else {
                unitCost = om.getUnitCost() == null || om.getUnitCost().compareTo(BigDecimal.ZERO) <= 0
                        ? currentAvgCost(doc.getWarehouseId(), row.getMaterialId()) : om.getUnitCost();
                inventoryService.stockIn(doc.getWarehouseId(), row.getMaterialId(), row.getQty(),
                        unitCost, row.getBatchNo(), "mfg_return", doc.getId(), operator);
                om.setReturnedQty(om.getReturnedQty().add(row.getQty()));
            }
            orderMaterialMapper.updateById(om);
            row.setUnitCost(unitCost);
            row.setAmount(unitCost.multiply(row.getQty()).setScale(2, RoundingMode.HALF_UP));
            itemMapper.updateById(row);
        }
        doc.setStatus("posted");
        issueMapper.updateById(doc);
        orderService.refreshStatus(doc.getOrderId());
        eventPublisher.publish("mfg", "issue", id, "posted",
                (isIssue ? "生产领料单 " : "生产退料单 ") + doc.getDocNo() + " 已过账",
                Map.of("docNo", doc.getDocNo(), "orderId", doc.getOrderId(), "itemCount", rows.size()));
    }

    @Transactional
    public void delete(Long id) {
        MfgIssueEntity doc = require(id);
        if (!"draft".equals(doc.getStatus())) {
            throw new BizException(400, "仅草稿领退料单可删除");
        }
        issueMapper.deleteById(id);
        itemMapper.delete(new LambdaQueryWrapper<MfgIssueItemEntity>()
                .eq(MfgIssueItemEntity::getIssueId, id));
    }

    private BigDecimal currentAvgCost(Long warehouseId, Long materialId) {
        InvStockEntity stock = inventoryService.getStock(warehouseId, materialId);
        return stock == null ? BigDecimal.ZERO : stock.getAvgCost();
    }
}
