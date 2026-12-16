package com.aierp.module.mfg.service;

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
import com.aierp.module.system.service.CustomFieldService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

/**
 * 生产订单：按 BOM 展开用料 → 下达 → 领料/退料（由 {@link MfgIssueService} 驱动）
 * → 完工入库（{@link MfgCompletionService}）→ 完工/关闭。
 */
@Service
public class MfgOrderService {

    private static final String TABLE_KEY = "mfg_order";

    private final MfgOrderMapper orderMapper;
    private final MfgOrderMaterialMapper materialMapper;
    private final BomService bomService;
    private final DocNoGenerator docNoGenerator;
    private final EventPublisher eventPublisher;
    private final CustomFieldService customFieldService;

    public MfgOrderService(MfgOrderMapper orderMapper, MfgOrderMaterialMapper materialMapper,
                           BomService bomService, DocNoGenerator docNoGenerator,
                           EventPublisher eventPublisher, CustomFieldService customFieldService) {
        this.orderMapper = orderMapper;
        this.materialMapper = materialMapper;
        this.bomService = bomService;
        this.docNoGenerator = docNoGenerator;
        this.eventPublisher = eventPublisher;
        this.customFieldService = customFieldService;
    }

    public Page<MfgOrderEntity> page(long page, long size, String status, Long materialId) {
        Page<MfgOrderEntity> result = orderMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<MfgOrderEntity>()
                        .eq(status != null && !status.isBlank(), MfgOrderEntity::getStatus, status)
                        .eq(materialId != null, MfgOrderEntity::getMaterialId, materialId)
                        .orderByDesc(MfgOrderEntity::getId));
        result.getRecords().forEach(this::fillExt);
        return result;
    }

    public MfgOrderEntity require(Long id) {
        MfgOrderEntity order = orderMapper.selectById(id);
        if (order == null) {
            throw new BizException(404, "生产订单不存在");
        }
        fillExt(order);
        return order;
    }

    private void fillExt(MfgOrderEntity order) {
        order.setExt(customFieldService.parseExt(order.getExtJson()));
    }

    public List<MfgOrderMaterialEntity> materials(Long orderId) {
        return materialMapper.selectList(new LambdaQueryWrapper<MfgOrderMaterialEntity>()
                .eq(MfgOrderMaterialEntity::getOrderId, orderId)
                .orderByAsc(MfgOrderMaterialEntity::getLineNo));
    }

    public MfgOrderMaterialEntity requireMaterial(Long orderId, Long materialId) {
        MfgOrderMaterialEntity row = materialMapper.selectOne(new LambdaQueryWrapper<MfgOrderMaterialEntity>()
                .eq(MfgOrderMaterialEntity::getOrderId, orderId)
                .eq(MfgOrderMaterialEntity::getMaterialId, materialId)
                .last("LIMIT 1"));
        if (row == null) {
            throw new BizException(400, "该物料不在生产订单用料清单中：materialId=" + materialId);
        }
        return row;
    }

    @Transactional
    public Long create(MfgOrderSaveReq req) {
        if (req.getWarehouseId().equals(req.getTargetWarehouseId())) {
            // 领料仓与完工仓允许相同（小工厂常见），仅提示不拦截
        }
        MfgBomEntity bom = req.getBomId() != null ? bomService.require(req.getBomId())
                : bomService.enabledBom(req.getMaterialId());
        if (bom == null) {
            throw new BizException(400, "该成品未启用 BOM，请先维护并启用物料清单");
        }
        if (!"enabled".equals(bom.getStatus())) {
            throw new BizException(400, "所选 BOM 未启用，不能用于生产订单");
        }
        if (req.getPlanStartDate() != null && req.getPlanEndDate() != null
                && req.getPlanEndDate().isBefore(req.getPlanStartDate())) {
            throw new BizException(400, "计划完工日期不能早于计划开工日期");
        }

        MfgOrderEntity order = new MfgOrderEntity();
        order.setDocNo(docNoGenerator.next("MO"));
        order.setMaterialId(req.getMaterialId());
        order.setBomId(bom.getId());
        order.setPlanQty(req.getPlanQty());
        order.setCompletedQty(BigDecimal.ZERO);
        order.setWarehouseId(req.getWarehouseId());
        order.setTargetWarehouseId(req.getTargetWarehouseId());
        order.setPlanStartDate(req.getPlanStartDate());
        order.setPlanEndDate(req.getPlanEndDate());
        order.setStatus("draft");
        order.setRemark(req.getRemark());
        order.setExtJson(customFieldService.serializeExt(
                customFieldService.validateAndNormalizeExt(TABLE_KEY, req.getExt())));
        orderMapper.insert(order);

        BigDecimal baseQty = bom.getBaseQty() == null || bom.getBaseQty().compareTo(BigDecimal.ZERO) == 0
                ? BigDecimal.ONE : bom.getBaseQty();
        int lineNo = 1;
        for (MfgBomItemEntity item : bomService.directComponents(bom.getId())) {
            BigDecimal required = req.getPlanQty()
                    .divide(baseQty, 8, RoundingMode.HALF_UP)
                    .multiply(item.getQtyPer())
                    .multiply(BigDecimal.ONE.add(BomService.lossFactor(item.getLossRate())))
                    .setScale(4, RoundingMode.HALF_UP);
            MfgOrderMaterialEntity row = new MfgOrderMaterialEntity();
            row.setOrderId(order.getId());
            row.setLineNo(lineNo++);
            row.setMaterialId(item.getComponentId());
            row.setRequiredQty(required);
            row.setIssuedQty(BigDecimal.ZERO);
            row.setReturnedQty(BigDecimal.ZERO);
            row.setUnitCost(BigDecimal.ZERO);
            materialMapper.insert(row);
        }
        eventPublisher.publish("mfg", "order", order.getId(), "created",
                "生产订单 " + order.getDocNo() + " 已创建",
                Map.of("docNo", order.getDocNo(), "planQty", req.getPlanQty(), "bomId", bom.getId()));
        return order.getId();
    }

    /** 下达：draft → released */
    @Transactional
    public void release(Long id) {
        MfgOrderEntity order = require(id);
        if (!"draft".equals(order.getStatus())) {
            throw new BizException(400, "仅草稿生产订单可下达");
        }
        if (materials(id).isEmpty()) {
            throw new BizException(400, "生产订单无用料清单，不能下达");
        }
        order.setStatus("released");
        orderMapper.updateById(order);
        eventPublisher.publish("mfg", "order", id, "released",
                "生产订单 " + order.getDocNo() + " 已下达", Map.of("docNo", order.getDocNo()));
    }

    /** 关闭：released / in_progress / completed → closed */
    @Transactional
    public void close(Long id) {
        MfgOrderEntity order = require(id);
        if ("closed".equals(order.getStatus())) {
            throw new BizException(400, "生产订单已关闭");
        }
        if ("draft".equals(order.getStatus()) || "cancelled".equals(order.getStatus())) {
            throw new BizException(400, "草稿或已取消的生产订单不能关闭，请直接删除");
        }
        order.setStatus("closed");
        orderMapper.updateById(order);
        eventPublisher.publish("mfg", "order", id, "closed",
                "生产订单 " + order.getDocNo() + " 已关闭", Map.of("docNo", order.getDocNo()));
    }

    /** 取消：仅未领料/未完工的 draft / released 可取消 */
    @Transactional
    public void cancel(Long id) {
        MfgOrderEntity order = require(id);
        if (!"draft".equals(order.getStatus()) && !"released".equals(order.getStatus())) {
            throw new BizException(400, "已投产的生产订单不能取消，请走完工或关闭");
        }
        order.setStatus("cancelled");
        orderMapper.updateById(order);
        eventPublisher.publish("mfg", "order", id, "cancelled",
                "生产订单 " + order.getDocNo() + " 已取消", Map.of("docNo", order.getDocNo()));
    }

    @Transactional
    public void delete(Long id) {
        MfgOrderEntity order = require(id);
        if (!"draft".equals(order.getStatus())) {
            throw new BizException(400, "仅草稿生产订单可删除");
        }
        orderMapper.deleteById(id);
        materialMapper.delete(new LambdaQueryWrapper<MfgOrderMaterialEntity>()
                .eq(MfgOrderMaterialEntity::getOrderId, id));
    }

    /** 领料/完工后刷新订单状态（不改动 closed/cancelled） */
    @Transactional
    public void refreshStatus(Long orderId) {
        MfgOrderEntity order = orderMapper.selectById(orderId);
        if (order == null) {
            return;
        }
        if ("closed".equals(order.getStatus()) || "cancelled".equals(order.getStatus())
                || "draft".equals(order.getStatus())) {
            return;
        }
        BigDecimal completed = order.getCompletedQty() == null ? BigDecimal.ZERO : order.getCompletedQty();
        if (completed.compareTo(order.getPlanQty()) >= 0) {
            order.setStatus("completed");
        } else if (completed.compareTo(BigDecimal.ZERO) > 0) {
            order.setStatus("in_progress");
        } else {
            order.setStatus("released");
        }
        orderMapper.updateById(order);
    }

    /** 累计材料成本（领料 - 退料），按领料登记单价 */
    public BigDecimal materialCost(Long orderId) {
        BigDecimal cost = BigDecimal.ZERO;
        for (MfgOrderMaterialEntity row : materials(orderId)) {
            BigDecimal netQty = row.getIssuedQty().subtract(row.getReturnedQty());
            cost = cost.add(netQty.multiply(row.getUnitCost() == null ? BigDecimal.ZERO : row.getUnitCost()));
        }
        return cost.setScale(2, RoundingMode.HALF_UP);
    }
}
