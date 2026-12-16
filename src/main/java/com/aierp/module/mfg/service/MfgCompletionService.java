package com.aierp.module.mfg.service;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.inventory.service.InventoryService;
import com.aierp.module.mfg.dto.MfgCompletionSaveReq;
import com.aierp.module.mfg.entity.MfgCompletionEntity;
import com.aierp.module.mfg.entity.MfgOrderEntity;
import com.aierp.module.mfg.mapper.MfgCompletionMapper;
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
 * 生产完工入库：草稿 → 过账（成品入库，单位材料成本按订单累计领料成本分摊）。
 *
 * 成本口径：
 * - 非最后一批：unitCost = 累计材料成本 / 计划产量；
 * - 最后一批（完工量达到计划量）：unitCost = (累计材料成本 - 已入库成本) / 本批数量，吸收尾差。
 */
@Service
public class MfgCompletionService {

    private static final String TABLE_KEY = "mfg_completion";

    private final MfgCompletionMapper completionMapper;
    private final MfgOrderService orderService;
    private final InventoryService inventoryService;
    private final DocNoGenerator docNoGenerator;
    private final EventPublisher eventPublisher;
    private final CustomFieldService customFieldService;

    public MfgCompletionService(MfgCompletionMapper completionMapper, MfgOrderService orderService,
                                InventoryService inventoryService, DocNoGenerator docNoGenerator,
                                EventPublisher eventPublisher, CustomFieldService customFieldService) {
        this.completionMapper = completionMapper;
        this.orderService = orderService;
        this.inventoryService = inventoryService;
        this.docNoGenerator = docNoGenerator;
        this.eventPublisher = eventPublisher;
        this.customFieldService = customFieldService;
    }

    public Page<MfgCompletionEntity> page(long page, long size, String status, Long orderId) {
        Page<MfgCompletionEntity> result = completionMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<MfgCompletionEntity>()
                        .eq(status != null && !status.isBlank(), MfgCompletionEntity::getStatus, status)
                        .eq(orderId != null, MfgCompletionEntity::getOrderId, orderId)
                        .orderByDesc(MfgCompletionEntity::getId));
        result.getRecords().forEach(this::fillExt);
        return result;
    }

    public MfgCompletionEntity require(Long id) {
        MfgCompletionEntity doc = completionMapper.selectById(id);
        if (doc == null) {
            throw new BizException(404, "完工入库单不存在");
        }
        fillExt(doc);
        return doc;
    }

    private void fillExt(MfgCompletionEntity doc) {
        doc.setExt(customFieldService.parseExt(doc.getExtJson()));
    }

    @Transactional
    public Long create(MfgCompletionSaveReq req) {
        MfgOrderEntity order = orderService.require(req.getOrderId());
        if (!"released".equals(order.getStatus()) && !"in_progress".equals(order.getStatus())) {
            throw new BizException(400, "仅已下达/生产中订单可完工入库");
        }
        BigDecimal newCompleted = order.getCompletedQty().add(req.getQty());
        if (newCompleted.compareTo(order.getPlanQty()) > 0) {
            BigDecimal remain = order.getPlanQty().subtract(order.getCompletedQty());
            throw new BizException(400, "完工数量超出计划剩余量：" + remain.stripTrailingZeros().toPlainString());
        }
        MfgCompletionEntity doc = new MfgCompletionEntity();
        doc.setDocNo(docNoGenerator.next("MC"));
        doc.setOrderId(req.getOrderId());
        doc.setWarehouseId(req.getWarehouseId());
        doc.setCompletionDate(req.getCompletionDate() == null ? LocalDate.now() : req.getCompletionDate());
        doc.setQty(req.getQty());
        doc.setUnitCost(BigDecimal.ZERO);
        doc.setAmount(BigDecimal.ZERO);
        doc.setStatus("draft");
        doc.setRemark(req.getRemark());
        doc.setExtJson(customFieldService.serializeExt(
                customFieldService.validateAndNormalizeExt(TABLE_KEY, req.getExt())));
        completionMapper.insert(doc);
        eventPublisher.publish("mfg", "completion", doc.getId(), "created",
                "完工入库单 " + doc.getDocNo() + " 已创建",
                Map.of("docNo", doc.getDocNo(), "orderId", req.getOrderId(), "qty", req.getQty()));
        return doc.getId();
    }

    @Transactional
    public void post(Long id, Long operator) {
        MfgCompletionEntity doc = require(id);
        if (!"draft".equals(doc.getStatus())) {
            throw new BizException(400, "仅草稿完工入库单可过账");
        }
        MfgOrderEntity order = orderService.require(doc.getOrderId());
        if ("closed".equals(order.getStatus()) || "cancelled".equals(order.getStatus())) {
            throw new BizException(400, "生产订单已关闭/取消，不能完工入库");
        }
        BigDecimal newCompleted = order.getCompletedQty().add(doc.getQty());
        if (newCompleted.compareTo(order.getPlanQty()) > 0) {
            throw new BizException(400, "完工数量超出计划产量");
        }

        BigDecimal totalCost = orderService.materialCost(order.getId());
        BigDecimal postedCost = postedCost(order.getId());
        boolean lastBatch = newCompleted.compareTo(order.getPlanQty()) >= 0;
        BigDecimal unitCost;
        if (lastBatch) {
            BigDecimal remainCost = totalCost.subtract(postedCost);
            unitCost = remainCost.compareTo(BigDecimal.ZERO) <= 0 ? BigDecimal.ZERO
                    : remainCost.divide(doc.getQty(), 4, RoundingMode.HALF_UP);
        } else {
            unitCost = totalCost.divide(order.getPlanQty(), 4, RoundingMode.HALF_UP);
        }
        BigDecimal amount = unitCost.multiply(doc.getQty()).setScale(2, RoundingMode.HALF_UP);

        inventoryService.stockIn(doc.getWarehouseId(), order.getMaterialId(), doc.getQty(),
                unitCost, "mfg_completion", doc.getId(), operator);

        doc.setUnitCost(unitCost);
        doc.setAmount(amount);
        doc.setStatus("posted");
        completionMapper.updateById(doc);

        order.setCompletedQty(newCompleted);
        orderService.refreshStatus(order.getId());

        eventPublisher.publish("mfg", "completion", id, "posted",
                "完工入库单 " + doc.getDocNo() + " 已过账",
                Map.of("docNo", doc.getDocNo(), "orderId", order.getId(),
                        "qty", doc.getQty(), "unitCost", unitCost, "amount", amount));
    }

    @Transactional
    public void delete(Long id) {
        MfgCompletionEntity doc = require(id);
        if (!"draft".equals(doc.getStatus())) {
            throw new BizException(400, "仅草稿完工入库单可删除");
        }
        completionMapper.deleteById(id);
    }

    private BigDecimal postedCost(Long orderId) {
        List<MfgCompletionEntity> list = completionMapper.selectList(
                new LambdaQueryWrapper<MfgCompletionEntity>()
                        .eq(MfgCompletionEntity::getOrderId, orderId)
                        .eq(MfgCompletionEntity::getStatus, "posted"));
        BigDecimal sum = BigDecimal.ZERO;
        for (MfgCompletionEntity c : list) {
            sum = sum.add(c.getAmount() == null ? BigDecimal.ZERO : c.getAmount());
        }
        return sum;
    }
}
